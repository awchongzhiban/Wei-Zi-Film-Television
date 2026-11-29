<template>
  <div class="danmaku-layer" :class="{ 'is-paused': paused }">
    <canvas ref="canvasRef" class="danmaku-canvas"></canvas>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, watch } from 'vue'
import type { DanmakuItem } from '@/api/danmaku'

/**
 * 高性能弹幕渲染引擎（Canvas 2D）。
 *
 * 设计要点：
 * 1. Canvas 渲染：相比 DOM 方案，数百条同屏弹幕时帧率稳定（DOM 会触发大量重排）；
 * 2. 轨道算法：滚动弹幕按轨道分配，避免重叠；顶部/底部固定弹幕独占轨道；
 * 3. 时间轴驱动：以视频 currentTime 为准，支持 seek / 倍速 / 暂停；
 * 4. 可见性自适应：页面隐藏或弹幕过载时自动降级（丢弃低权重弹幕），保证主播放流畅。
 */
const props = withDefaults(
  defineProps<{
    /** 弹幕数据源（已按 progress 升序） */
    list: DanmakuItem[]
    /** 当前播放时间（秒），由播放器 timeupdate 驱动 */
    currentTime: number
    /** 是否暂停 */
    paused?: boolean
    /** 播放速率，用于同步弹幕滚动速度 */
    rate?: number
    /** 是否显示弹幕 */
    visible?: boolean
    /** 透明度 0~1 */
    opacity?: number
    /** 显示区域占容器高度比例（避免遮挡字幕，默认 0.5 仅上半屏） */
    displayArea?: number
    /** 字号缩放系数（小窗时缩小） */
    fontScale?: number
    /** 不透明度过滤：低于该权重的弹幕不显示（举报降权） */
    minWeight?: number
    /** 屏蔽词列表 */
    blockWords?: string[]
  }>(),
  {
    list: () => [],
    currentTime: 0,
    paused: false,
    rate: 1,
    visible: true,
    opacity: 1,
    displayArea: 0.5,
    fontScale: 1,
    minWeight: 0,
    blockWords: () => []
  }
)

const emit = defineEmits<{
  (e: 'click-danmaku', item: DanmakuItem): void
}>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
let ctx: CanvasRenderingContext2D | null = null
let rafId = 0

/** 轨道高度（px），与字号相关 */
const TRACK_HEIGHT = ref(32)

interface ActiveDanmaku {
  item: DanmakuItem
  /** 轨道索引 */
  track: number
  /** 该弹幕进入屏幕的绝对时间（秒，视频时间轴） */
  enterTime: number
  /** 弹幕宽度（px） */
  width: number
  /** 是否已测量过宽度 */
  measured: boolean
  /** 文本测量缓存 key */
  key: string
}

/** 正在显示的弹幕 */
const activeList = ref<ActiveDanmaku[]>([])
/** 轨道占用情况：记录每条轨道上最后一条弹幕的"离开时间"与"右边缘离开时间" */
interface TrackState {
  /** 该轨道下一条弹幕最早可进入的时间 */
  freeAt: number
  /** 顶部/底部固定弹幕的占用结束时间 */
  fixedUntil: number
}
let tracks: TrackState[] = []
/** 数据源游标：避免每次全量扫描 */
let sourceCursor = 0

/** DPR，适配高清屏 */
let dpr = 1
let cssWidth = 0
let cssHeight = 0

/** 上次渲染时间戳（秒，视频时间轴） */
let lastVideoTime = 0

/** 弹幕滚动时长（秒），B站约 8s，这里按屏宽自适应 */
const SCROLL_DURATION = 8

function measureText(text: string, fontSize: number): number {
  if (!ctx) return text.length * fontSize * 0.6
  ctx.font = `${fontSize}px "Microsoft YaHei", sans-serif`
  return ctx.measureText(text).width
}

/** 计算某条弹幕的显示字号 */
function resolveFontSize(item: DanmakuItem): number {
  const base = item.fontsize || 25
  // 以 1080p 高度为基准做响应式缩放，再乘用户自定义系数
  const scale = cssHeight > 0 ? Math.min(1.2, Math.max(0.6, cssHeight / 540)) : 1
  return Math.round(base * scale * props.fontScale)
}

/** 判断是否应过滤该弹幕 */
function shouldFilter(item: DanmakuItem): boolean {
  if (props.blockWords.length > 0) {
    for (const w of props.blockWords) {
      if (w && item.content.includes(w)) return true
    }
  }
  if ((item.weight ?? 10) < props.minWeight) return true
  return false
}

/** 初始化轨道 */
function initTracks() {
  const usableHeight = cssHeight * props.displayArea
  const count = Math.max(1, Math.floor(usableHeight / TRACK_HEIGHT.value))
  tracks = Array.from({ length: count }, () => ({ freeAt: 0, fixedUntil: 0 }))
}

/** 为滚动弹幕分配轨道 */
function allocateScrollTrack(width: number, now: number, duration: number): number {
  // 轨道可进入条件：
  // 1) 上一条已进入足够久（不追尾）：freeAt <= now
  // 2) 上一条尾部完全离开右边界后，新弹幕不会追尾
  for (let i = 0; i < tracks.length; i++) {
    const t = tracks[i]
    if (t.freeAt <= now && t.fixedUntil <= now) {
      t.freeAt = now + (width / (cssWidth + width)) * duration * 0.35
      return i
    }
  }
  // 轨道全满：选 freeAt 最小的轨道（轻微重叠，保证弹幕不丢失）
  let minIdx = 0
  for (let i = 1; i < tracks.length; i++) {
    if (tracks[i].freeAt < tracks[minIdx].freeAt) minIdx = i
  }
  return minIdx
}

/** 为固定弹幕（顶部/底部）分配轨道 */
function allocateFixedTrack(mode: number, now: number): number {
  // 顶部从上往下，底部从下往上，避免与滚动弹幕抢轨道
  const half = Math.floor(tracks.length / 2)
  const range = mode === 3 ? [0, half] : [half, tracks.length]
  for (let i = range[0]; i < range[1]; i++) {
    if (tracks[i].fixedUntil <= now) {
      tracks[i].fixedUntil = now + 4 // 固定弹幕停留 4 秒
      return i
    }
  }
  return -1
}

/** 同步数据源：把到达时间点的弹幕加入活动列表 */
function feedDanmaku(now: number) {
  const list = props.list
  while (sourceCursor < list.length && list[sourceCursor].progress / 1000 <= now) {
    const item = list[sourceCursor]
    sourceCursor++
    if (!item || !item.content) continue
    if (shouldFilter(item)) continue
    // 只处理 1(滚动) 2(底部) 3(顶部)，其余按滚动处理
    const mode = item.mode === 2 || item.mode === 3 ? item.mode : 1
    const fontSize = resolveFontSize(item)
    const width = measureText(item.content, fontSize)
    let track: number
    if (mode === 1) {
      track = allocateScrollTrack(width, now, SCROLL_DURATION)
    } else {
      track = allocateFixedTrack(mode, now)
    }
    if (track < 0) continue
    activeList.value.push({
      item,
      track,
      enterTime: now,
      width,
      measured: true,
      key: `${item.id}`
    })
  }
}

/** 清理已离开屏幕的弹幕 */
function cleanup(now: number) {
  if (activeList.value.length === 0) return
  activeList.value = activeList.value.filter((d) => {
    if (d.item.mode === 2 || d.item.mode === 3) {
      // 固定弹幕：停留 4 秒
      return now - d.enterTime < 4
    }
    // 滚动弹幕：完全离开屏幕后移除
    const elapsed = (now - d.enterTime) * props.rate
    const progress = elapsed / SCROLL_DURATION
    return progress <= 1
  })
}

/** 渲染一帧 */
function render(now: number) {
  if (!ctx) return
  ctx.clearRect(0, 0, cssWidth, cssHeight)
  if (!props.visible) return

  ctx.save()
  ctx.globalAlpha = props.opacity

  for (const d of activeList.value) {
    const fontSize = resolveFontSize(d.item)
    const color = '#' + ((d.item.color ?? 0xffffff) >>> 0).toString(16).padStart(6, '0')
    ctx.font = `${fontSize}px "Microsoft YaHei", sans-serif`
    ctx.textBaseline = 'top'

    let x = 0
    let y = d.track * TRACK_HEIGHT.value

    if (d.item.mode === 2) {
      // 底部固定：居中
      x = (cssWidth - d.width) / 2
      y = cssHeight * props.displayArea - (d.track - Math.floor(tracks.length / 2) + 1) * TRACK_HEIGHT.value
      y = Math.max(0, y)
    } else if (d.item.mode === 3) {
      // 顶部固定：居中
      x = (cssWidth - d.width) / 2
    } else {
      // 滚动：从右向左
      const elapsed = (now - d.enterTime) * props.rate
      const progress = elapsed / SCROLL_DURATION
      x = cssWidth - progress * (cssWidth + d.width)
    }

    // 描边增强可读性（深色描边，兼容浅色背景）
    ctx.strokeStyle = 'rgba(0,0,0,0.65)'
    ctx.lineWidth = Math.max(2, fontSize / 10)
    ctx.strokeText(d.item.content, x, y)
    ctx.fillStyle = color
    ctx.fillText(d.item.content, x, y)

    // 自己发送的弹幕加高亮边框
    if (d.item.self) {
      ctx.strokeStyle = 'rgba(251,114,153,0.9)'
      ctx.lineWidth = 1
      ctx.strokeRect(x - 4, y - 2, d.width + 8, fontSize + 6)
    }
  }

  ctx.restore()
}

/** 主循环 */
function loop(_ts: number) {
  rafId = requestAnimationFrame(loop)
  if (!ctx) return
  const now = props.currentTime

  // 暂停时不再推进弹幕，但仍需渲染（保持画面）
  if (props.paused) {
    render(now)
    return
  }
  // seek 检测：时间跳变超过 1 秒，重置状态
  if (Math.abs(now - lastVideoTime) > 1) {
    resetTo(now)
  }
  lastVideoTime = now

  feedDanmaku(now)
  cleanup(now)
  render(now)

  // 过载保护：活动弹幕过多时提升清理力度（丢弃最老的）
  if (activeList.value.length > 300) {
    activeList.value.splice(0, activeList.value.length - 300)
  }
}

/** 跳转到指定时间（重置弹幕状态） */
function resetTo(time: number) {
  activeList.value = []
  tracks.forEach((t) => {
    t.freeAt = 0
    t.fixedUntil = 0
  })
  // 二分查找起始游标
  const list = props.list
  let lo = 0
  let hi = list.length
  while (lo < hi) {
    const mid = (lo + hi) >> 1
    if (list[mid].progress / 1000 < time) lo = mid + 1
    else hi = mid
  }
  sourceCursor = lo
  lastVideoTime = time
}

/** 尺寸自适应 */
function resize() {
  const canvas = canvasRef.value
  const parent = canvas?.parentElement
  if (!canvas || !parent) return
  dpr = window.devicePixelRatio || 1
  cssWidth = parent.clientWidth
  cssHeight = parent.clientHeight
  canvas.width = Math.floor(cssWidth * dpr)
  canvas.height = Math.floor(cssHeight * dpr)
  canvas.style.width = cssWidth + 'px'
  canvas.style.height = cssHeight + 'px'
  if (ctx) {
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  }
  // 轨道高度随容器高度自适应
  TRACK_HEIGHT.value = Math.max(24, Math.round(cssHeight * 0.055))
  initTracks()
  resetTo(props.currentTime)
}

let resizeObserver: ResizeObserver | null = null

onMounted(() => {
  const canvas = canvasRef.value
  if (!canvas) return
  ctx = canvas.getContext('2d')
  resize()
  if (typeof ResizeObserver !== 'undefined') {
    resizeObserver = new ResizeObserver(() => resize())
    if (canvas.parentElement) resizeObserver.observe(canvas.parentElement)
  } else {
    window.addEventListener('resize', resize)
  }
  rafId = requestAnimationFrame(loop)
})

onBeforeUnmount(() => {
  cancelAnimationFrame(rafId)
  if (resizeObserver) resizeObserver.disconnect()
  else window.removeEventListener('resize', resize)
  activeList.value = []
})

// 弹幕源变化时重置游标
watch(
  () => props.list,
  () => {
    resetTo(props.currentTime)
  },
  { deep: false }
)

// 显示区域/字号变化时重建轨道
watch([() => props.displayArea, () => props.fontScale], () => {
  initTracks()
})

defineExpose({
  /** 供播放器在 seek 后调用，立即重置弹幕 */
  seek: (time: number) => resetTo(time)
})
</script>

<style scoped lang="scss">
.danmaku-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
  z-index: 5;
  overflow: hidden;
}
.danmaku-canvas {
  display: block;
  width: 100%;
  height: 100%;
}
</style>
