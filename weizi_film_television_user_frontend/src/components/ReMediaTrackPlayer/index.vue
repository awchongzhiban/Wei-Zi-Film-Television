<template>
  <div class="re-media-track-player">
    <div ref="player" class="re-media-track-player-video">
      <div
        class="re-media-wrap"
        @mousemove="onPreviewMouseMove"
        @mouseleave="onPreviewMouseLeave"
      >
        <video
          ref="videoRef"
          class="re-media-video"
          :poster="poster || undefined"
          controls
          playsinline
          preload="metadata"
          crossorigin="anonymous"
          @loadedmetadata="onLoadedMetadata"
          @timeupdate="onTimeUpdate"
          @play="onPlay"
          @pause="onPause"
          @error="onVideoError"
          @waiting="onWaiting"
          @playing="onPlaying"
        ></video>

        <!-- 拖动预览缩略图（类腾讯视频） -->
        <div
          v-if="hoverPreview.visible"
          class="thumb-preview"
          :style="{ left: hoverPreview.left + 'px', top: hoverPreview.top + 'px' }"
        >
          <div
            class="thumb-img"
            :style="{
              backgroundImage: `url(${hoverPreview.url})`,
              backgroundPosition: `-${hoverPreview.x}px -${hoverPreview.y}px`,
              width: hoverPreview.w + 'px',
              height: hoverPreview.h + 'px'
            }"
          ></div>
          <div class="thumb-time">{{ hoverPreview.time }}</div>
        </div>

        <!-- 弹幕层 -->
        <DanmakuLayer
          v-if="danmakuEnabled"
          :list="danmakuList"
          :current-time="danmakuTime"
          :paused="danmakuPaused"
          :visible="danmakuVisible"
          :opacity="danmakuOpacity"
          :display-area="danmakuArea"
          :min-weight="0"
        />

        <!-- 加载中遮罩 -->
        <div v-if="isBuffering" class="re-media-loading">
          <div class="re-media-spinner"></div>
        </div>

        <!-- 播放错误 -->
        <div v-if="showError" class="re-media-error">
          <div class="re-media-error-text">{{ errorMessage }}</div>
          <button class="re-media-retry" @click="retry">重试</button>
        </div>
      </div>

      <!-- 音轨 / 字幕控制栏 -->
      <div v-if="showControls" class="re-media-controls-bar">
        <!-- 音轨切换 -->
        <div v-if="audioTracks.length > 1" class="re-media-control-group">
          <span class="re-media-control-label">🎵 音轨</span>
          <select
            v-model="activeAudioIndex"
            class="re-media-select"
            @change="switchAudioTrack(activeAudioIndex)"
          >
            <option
              v-for="(t, i) in audioTracks"
              :key="'a' + i"
              :value="i"
            >{{ t.label }}</option>
          </select>
        </div>

        <!-- 字幕切换 -->
        <div v-if="subtitleTracks.length > 0" class="re-media-control-group">
          <span class="re-media-control-label">💬 字幕</span>
          <select
            v-model="activeSubtitleIndex"
            class="re-media-select"
            @change="switchSubtitleTrack(activeSubtitleIndex)"
          >
            <option :value="-1">关闭字幕</option>
            <option
              v-for="(t, i) in subtitleTracks"
              :key="'s' + i"
              :value="i"
            >{{ t.label }}</option>
          </select>
        </div>

        <!-- 清晰度切换：hls.levels 数据本来就有，之前只做了只读展示，
             用户无法锁档（网络一波动就被自动降到低清）。这里补上手动选择。 -->
        <div v-if="qualityLevels.length > 1" class="re-media-control-group">
          <span class="re-media-control-label">🎞️ 清晰度</span>
          <select
            v-model="selectedLevel"
            class="re-media-select"
            @change="switchQuality(Number(selectedLevel))"
          >
            <option :value="-1">自动</option>
            <option
              v-for="lv in qualityLevels"
              :key="'q' + lv.index"
              :value="lv.index"
            >{{ lv.label }}</option>
          </select>
        </div>
        <!-- 档位少于 2 个时无可选项，退化成原来的只读角标 -->
        <div v-else-if="currentQuality" class="re-media-quality-badge">
          {{ currentQuality }}
        </div>

        <!-- 倍速播放 -->
        <div class="re-media-control-group">
          <span class="re-media-control-label">⏩ 倍速</span>
          <select
            v-model="playbackRate"
            class="re-media-select"
            @change="switchPlaybackRate(Number(playbackRate))"
          >
            <option v-for="r in RATE_OPTIONS" :key="r" :value="r">
              {{ r === 1 ? '正常' : r + 'x' }}
            </option>
          </select>
        </div>
      </div>

      <!-- 弹幕发送栏 -->
      <div v-if="danmakuEnabled" class="danmaku-bar">
        <!-- 弹幕开关 -->
        <button
          class="dm-btn dm-toggle"
          :class="{ 'is-off': !danmakuVisible }"
          :title="danmakuVisible ? '关闭弹幕' : '开启弹幕'"
          @click="danmakuVisible = !danmakuVisible; onDanmakuSettingsChange()"
        >
          {{ danmakuVisible ? '弹幕开' : '弹幕关' }}
        </button>

        <!-- 模式切换 -->
        <div class="dm-mode-group">
          <button
            v-for="m in [{ v: 1, t: '滚动' }, { v: 2, t: '底部' }, { v: 3, t: '顶部' }]"
            :key="m.v"
            class="dm-mode-btn"
            :class="{ 'is-active': danmakuMode === m.v }"
            @click="danmakuMode = m.v; onDanmakuSettingsChange()"
          >{{ m.t }}</button>
        </div>

        <!-- 颜色选择 -->
        <div class="dm-color-group">
          <button
            v-for="c in COLOR_PRESETS"
            :key="c.value"
            class="dm-color-btn"
            :class="{ 'is-active': danmakuColor === c.value }"
            :style="{ background: '#' + c.value.toString(16).padStart(6, '0') }"
            :title="c.label"
            @click="danmakuColor = c.value; onDanmakuSettingsChange()"
          ></button>
        </div>

        <!-- 字号 -->
        <select
          v-model="danmakuFontSize"
          class="dm-select"
          @change="onDanmakuSettingsChange()"
        >
          <option :value="18">小</option>
          <option :value="25">标准</option>
          <option :value="36">大</option>
        </select>

        <!-- 输入框 -->
        <input
          v-model="danmakuInput"
          class="dm-input"
          type="text"
          maxlength="100"
          placeholder="发个友善的弹幕见证当下"
          @keyup.enter="sendDanmaku"
        />
        <span class="dm-counter">{{ danmakuInput.length }}/100</span>

        <button
          class="dm-btn dm-send"
          :disabled="danmakuSending || !danmakuInput.trim()"
          @click="sendDanmaku"
        >
          {{ danmakuSending ? '发送中' : '发送' }}
        </button>

        <!-- 弹幕设置 -->
        <el-popover
          v-model:visible="showDanmakuSettings"
          placement="top"
          :width="240"
          trigger="click"
        >
          <template #reference>
            <button class="dm-btn dm-settings" title="弹幕设置">⚙</button>
          </template>
          <div class="dm-settings-panel">
            <div class="dm-setting-row">
              <span>不透明度</span>
              <input
                v-model.number="danmakuOpacity"
                type="range"
                min="0.2"
                max="1"
                step="0.1"
                @change="onDanmakuSettingsChange()"
              />
              <span class="dm-val">{{ Math.round(danmakuOpacity * 100) }}%</span>
            </div>
            <div class="dm-setting-row">
              <span>显示区域</span>
              <input
                v-model.number="danmakuArea"
                type="range"
                min="0.2"
                max="1"
                step="0.1"
                @change="onDanmakuSettingsChange()"
              />
              <span class="dm-val">{{ Math.round(danmakuArea * 100) }}%</span>
            </div>
            <div class="dm-setting-tip">共 {{ danmakuCount }} 条弹幕</div>
          </div>
        </el-popover>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import Hls from 'hls.js'
import { ElMessage } from 'element-plus'
import DanmakuLayer from '@/components/DanmakuLayer/index.vue'
import {
  getDanmakuList,
  sendDanmaku as sendDanmakuApi,
  type DanmakuItem
} from '@/api/danmaku'

const API_BASE = import.meta.env.VITE_APP_BASE_API || ''
const THUMB_BASE = `${API_BASE}/user/media/playback/thumbnails`

const props = withDefaults(
  defineProps<{
    md5?: string
    poster?: string
    autoplay?: boolean
    previewSeconds?: number
    vipRequired?: boolean
    /** 内容ID（新内容体系），与 md5 二者提供其一即可定位弹幕 */
    contentId?: number | null
    /** 剧集ID（剧集类内容） */
    episodeId?: number | null
    /** 是否启用弹幕，默认开启 */
    danmakuEnabled?: boolean
    /** 初始续播秒数（从观看历史恢复） */
    resumeSeconds?: number
  }>(),
  {
    md5: '',
    poster: '',
    autoplay: false,
    previewSeconds: 0,
    vipRequired: false,
    contentId: null,
    episodeId: null,
    danmakuEnabled: true,
    resumeSeconds: 0
  }
)

const emit = defineEmits<{
  (e: 'back'): void
  (e: 'login'): void
  (e: 'access-denied'): void
  (e: 'preview-end'): void
}>()

const player = ref<HTMLElement | null>(null)
const videoRef = ref<HTMLVideoElement | null>(null)
const isBuffering = ref(false)
const showError = ref(false)
const errorMessage = ref('')
const isPausedManually = ref(false)
const showControls = ref(false)


// ---------- 音轨 ----------
interface TrackItem { label: string; uri: string }
const audioTracks = ref<TrackItem[]>([])
const activeAudioIndex = ref(0)

// ---------- 字幕 ----------
interface SubtitleTrack { label: string; language: string; url: string; srclang: string }
const subtitleTracks = ref<SubtitleTrack[]>([])
const activeSubtitleIndex = ref(-1)

// ---------- 分辨率 ----------
const currentQuality = ref('')
/** 可选清晰度档位（来自 hls.levels）。多于 1 档时才提供切换，否则保持只读角标 */
interface QualityLevel { index: number; label: string; height: number }
const qualityLevels = ref<QualityLevel[]>([])
// -1 = 自动（HLS 自适应），其余为 levels 下标
const selectedLevel = ref(-1)

// ---------- 倍速 ----------
const RATE_OPTIONS = [0.5, 0.75, 1, 1.25, 1.5, 2]
const playbackRate = ref(1)

/**
 * 播放器偏好持久化：倍速、音量、静音、清晰度。
 *
 * 这些都是"每次打开都要重新调"的高频设置——尤其倍速和音量，
 * 家里人看剧基本固定一个偏好，不记下来等于每次重复操作。
 * 与弹幕设置同理，存 localStorage；读写都做异常保护，
 * 隐私模式下 localStorage 可能不可用，不能因此让播放器崩掉。
 */
const PLAYER_PREFS_KEY = 'weizi-player-prefs'

function loadPlayerPrefs() {
  try {
    const raw = localStorage.getItem(PLAYER_PREFS_KEY)
    if (!raw) return
    const p = JSON.parse(raw)
    if (typeof p.rate === 'number' && RATE_OPTIONS.includes(p.rate)) {
      playbackRate.value = p.rate
    }
    if (typeof p.volume === 'number' && p.volume >= 0 && p.volume <= 1) {
      savedVolume.value = p.volume
    }
    if (typeof p.muted === 'boolean') {
      savedMuted.value = p.muted
    }
    // 按"高度"而非 levels 下标记忆：不同影片的档位数量与顺序可能不同，
    // 存下标会导致 A 片选的 1080p 到 B 片变成 480p。
    if (typeof p.levelHeight === 'number' && p.levelHeight > 0) {
      savedHeight = p.levelHeight
    }
  } catch (e) { /* 忽略：设置损坏不应影响播放 */ }
}

function savePlayerPrefs() {
  try {
    const lv = selectedLevel.value >= 0
      ? qualityLevels.value.find(q => q.index === selectedLevel.value)
      : null
    localStorage.setItem(PLAYER_PREFS_KEY, JSON.stringify({
      rate: playbackRate.value,
      volume: videoRef.value?.volume ?? savedVolume.value,
      muted: videoRef.value?.muted ?? savedMuted.value,
      // -1（自动）存 0，表示不锁档
      levelHeight: lv ? lv.height : 0
    }))
  } catch (e) { /* 忽略 */ }
}

// 待应用到 <video> 的初始值（等元数据就绪后再设，避免被浏览器默认值覆盖）
const savedVolume = ref(1)
const savedMuted = ref(false)
/** 上次锁定的档位高度；0 = 未锁定（自动） */
let savedHeight = 0

// ---------- 拖动预览缩略图（类腾讯视频） ----------
interface ThumbCue {
  start: number
  end: number
  sheet: string
  x: number
  y: number
  w: number
  h: number
}
const thumbnails = ref<ThumbCue[]>([])
const hoverPreview = ref<{
  visible: boolean
  left: number
  top: number
  url: string
  x: number
  y: number
  w: number
  h: number
  time: string
}>({ visible: false, left: 0, top: 0, url: '', x: 0, y: 0, w: 0, h: 0, time: '00:00' })

function parseVttTime(t: string): number {
  const parts = t.split(':')
  if (parts.length === 3) return +parts[0] * 3600 + +parts[1] * 60 + +parts[2]
  if (parts.length === 2) return +parts[0] * 60 + +parts[1]
  return +parts[0]
}
function formatTime(sec: number): string {
  const s = Math.max(0, Math.floor(sec))
  const mm = String(Math.floor(s / 60)).padStart(2, '0')
  const ss = String(s % 60).padStart(2, '0')
  return `${mm}:${ss}`
}
function loadThumbnails() {
  if (!props.md5) return
  fetch(`${THUMB_BASE}/${props.md5}/vtt`)
    .then(r => (r.ok ? r.text() : Promise.reject()))
    .then(text => {
      const cues: ThumbCue[] = []
      const blocks = text.replace(/\r/g, '').split('\n\n')
      for (const b of blocks) {
        const lines = b.split('\n').map(l => l.trim()).filter(Boolean)
        if (lines.length < 2) continue
        const tm = lines[0].match(/([\d:.]+)\s*-->\s*([\d:.]+)/)
        const im = lines[1].match(/(sprite_\d+)\.jpg#xywh=(\d+),(\d+),(\d+),(\d+)/)
        if (!tm || !im) continue
        cues.push({
          start: parseVttTime(tm[1]),
          end: parseVttTime(tm[2]),
          sheet: im[1].replace('sprite_', ''),
          x: +im[2],
          y: +im[3],
          w: +im[4],
          h: +im[5]
        })
      }
      thumbnails.value = cues
    })
    .catch(() => {})
}
/**
 * 底部原生控制条的大致高度。
 * 缩略图只在鼠标处于这个区域（也就是悬浮进度条附近）时才弹出——
 * 之前绑在整个画面上，鼠标随便移一下就弹缩略图，很干扰观看。
 */
const CONTROL_BAR_HEIGHT = 60

function onPreviewMouseMove(e: MouseEvent) {
  if (!thumbnails.value.length || !videoRef.value) return
  const v = videoRef.value
  if (!v.duration || isNaN(v.duration)) return
  const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
  const x = e.clientX - rect.left
  // 只在底部控制条区域响应，贴近主流视频站"悬停进度条才预览"的行为
  const fromBottom = rect.bottom - e.clientY
  if (fromBottom > CONTROL_BAR_HEIGHT) {
    hoverPreview.value.visible = false
    return
  }
  const ratio = Math.min(1, Math.max(0, x / rect.width))
  const time = ratio * v.duration
  const cue =
    thumbnails.value.find(c => time >= c.start && time < c.end) ||
    thumbnails.value[thumbnails.value.length - 1]
  if (!cue) return
  hoverPreview.value = {
    visible: true,
    left: Math.min(rect.width - cue.w - 12, Math.max(12, x - cue.w / 2)),
    top: 16,
    url: `${THUMB_BASE}/${props.md5}/sprite/${cue.sheet}`,
    x: cue.x,
    y: cue.y,
    w: cue.w,
    h: cue.h,
    time: formatTime(time)
  }
}
function onPreviewMouseLeave() {
  hoverPreview.value.visible = false
}

const masterUrl = computed(() => `${API_BASE}/user/media/playback/m3u8/${props.md5}`)

let hls: Hls | null = null

function onLoadedMetadata() {}
function onWaiting() {
  isBuffering.value = true
}
function onPlaying() {
  isBuffering.value = false
}
function onPlay() {
  danmakuPaused.value = false
}
function onPause() {
  danmakuPaused.value = true
}

// ---------- 观看历史进度上报 ----------
let lastReportTime = 0
function reportHistoryProgress() {
  if (!props.md5) return
  const token = localStorage.getItem('weiziUserToken') || ''
  if (!token) return
  const v = videoRef.value
  if (!v || !v.duration || isNaN(v.duration)) return
  const cur = Math.floor(v.currentTime)
  const dur = Math.floor(v.duration)
  // 每 15 秒上报一次，避免频繁请求
  if (cur - lastReportTime < 15) return
  lastReportTime = cur
  fetch(`${API_BASE}/user/interaction/history/report?movieMd5=${encodeURIComponent(props.md5)}&progressSeconds=${cur}&durationSeconds=${dur}`, {
    method: 'POST',
    headers: { 'Weizi-User-Authorization': token }
  }).catch(() => {})
}
function flushHistoryProgress() {
  if (!props.md5) return
  const token = localStorage.getItem('weiziUserToken') || ''
  if (!token) return
  const v = videoRef.value
  if (!v || !v.duration || isNaN(v.duration)) return
  const cur = Math.floor(v.currentTime)
  const dur = Math.floor(v.duration)
  fetch(`${API_BASE}/user/interaction/history/report?movieMd5=${encodeURIComponent(props.md5)}&progressSeconds=${cur}&durationSeconds=${dur}`, {
    method: 'POST',
    headers: { 'Weizi-User-Authorization': token }
  }).catch(() => {})
}

function onTimeUpdate() {
  // 同步弹幕时间轴
  if (videoRef.value) {
    danmakuTime.value = videoRef.value.currentTime
  }
  // 上报观看进度（仅登录用户）
  reportHistoryProgress()
  if (props.previewSeconds > 0 && videoRef.value && videoRef.value.currentTime >= props.previewSeconds) {
    isPausedManually.value = true
    videoRef.value.pause()
    hls?.stopLoad?.()
    emit('preview-end')
  }
}

// ---------------- 弹幕 ----------------
const danmakuList = ref<DanmakuItem[]>([])
const danmakuTime = ref(0)
const danmakuPaused = ref(true)
const danmakuVisible = ref(true)
const danmakuOpacity = ref(1)
const danmakuArea = ref(0.5)
const danmakuCount = ref(0)
const danmakuLoading = ref(false)

/** 发送表单 */
const danmakuInput = ref('')
const danmakuMode = ref(1) // 1滚动 2底部 3顶部
const danmakuColor = ref(0xffffff)
const danmakuFontSize = ref(25) // 18小 25标准 36大
const danmakuSending = ref(false)
const showDanmakuSettings = ref(false)

const COLOR_PRESETS = [
  { label: '白', value: 0xffffff },
  { label: '红', value: 0xff0000 },
  { label: '橙', value: 0xff9900 },
  { label: '黄', value: 0xffff00 },
  { label: '绿', value: 0x00ff00 },
  { label: '青', value: 0x00ffff },
  { label: '蓝', value: 0x0000ff },
  { label: '紫', value: 0xff00ff }
]

const danmakuTarget = computed(() => ({
  contentId: props.contentId,
  episodeId: props.episodeId,
  movieMd5: props.md5 || undefined
}))

/** 弹幕设置持久化 key */
const DM_SETTINGS_KEY = 'weizi-danmaku-settings'

function loadDanmakuSettings() {
  try {
    const raw = localStorage.getItem(DM_SETTINGS_KEY)
    if (raw) {
      const s = JSON.parse(raw)
      if (typeof s.visible === 'boolean') danmakuVisible.value = s.visible
      if (typeof s.opacity === 'number') danmakuOpacity.value = s.opacity
      if (typeof s.area === 'number') danmakuArea.value = s.area
      if (typeof s.mode === 'number') danmakuMode.value = s.mode
      if (typeof s.color === 'number') danmakuColor.value = s.color
      if (typeof s.fontSize === 'number') danmakuFontSize.value = s.fontSize
    }
  } catch (e) { /* 忽略 */ }
}
function saveDanmakuSettings() {
  try {
    localStorage.setItem(DM_SETTINGS_KEY, JSON.stringify({
      visible: danmakuVisible.value,
      opacity: danmakuOpacity.value,
      area: danmakuArea.value,
      mode: danmakuMode.value,
      color: danmakuColor.value,
      fontSize: danmakuFontSize.value
    }))
  } catch (e) { /* 忽略 */ }
}

/** 加载弹幕数据 */
async function loadDanmaku() {
  const target = danmakuTarget.value
  if (!target.contentId && !target.movieMd5) return
  danmakuLoading.value = true
  try {
    const res: any = await getDanmakuList({ ...target, limit: 8000 })
    const list = res?.data?.data || res?.data || []
    danmakuList.value = Array.isArray(list) ? list : []
    danmakuCount.value = danmakuList.value.length
  } catch (e) {
    danmakuList.value = []
  } finally {
    danmakuLoading.value = false
  }
}

/** 发送弹幕 */
async function sendDanmaku() {
  const text = danmakuInput.value.trim()
  if (!text) return
  if (text.length > 100) {
    ElMessage.warning('弹幕最多 100 个字')
    return
  }
  const v = videoRef.value
  if (!v) return
  danmakuSending.value = true
  try {
    const res: any = await sendDanmakuApi({
      ...danmakuTarget.value,
      content: text,
      // 后端以毫秒存储
      videoTime: Math.round(v.currentTime * 1000),
      mode: danmakuMode.value,
      fontSize: danmakuFontSize.value,
      color: danmakuColor.value
    })
    if (res?.data?.code === 200) {
      danmakuInput.value = ''
      // 本地即时上屏，无需等待重新拉取
      const created = res.data.data
      if (created && created.id) {
        danmakuList.value.push({ ...created, self: true })
        danmakuList.value.sort((a, b) => a.progress - b.progress)
        danmakuCount.value = danmakuList.value.length
      }
      ElMessage.success('发送成功')
    } else {
      ElMessage.error(res?.data?.msg || '发送失败')
    }
  } catch (e: any) {
    ElMessage.error(typeof e === 'string' ? e : '发送失败，请稍后重试')
  } finally {
    danmakuSending.value = false
  }
}

function onDanmakuSettingsChange() {
  saveDanmakuSettings()
}

/** seek 后同步弹幕（由播放器调用） */
function seekDanmaku(time: number) {
  danmakuTime.value = time
}
function onVideoError() {
  showError.value = true
  errorMessage.value = '视频加载失败，请稍后重试'
}

function retry() {
  showError.value = false
  destroyHls()
  nextTick(() => initPlayer())
}

function destroyHls() {
  try {
    hls?.destroy()
  } catch (e) {}
  hls = null
}

function switchAudioTrack(index: number) {
  if (!hls) return
  hls.audioTrack = index
  activeAudioIndex.value = index
}

/** 切换倍速 */
function switchPlaybackRate(rate: number) {
  const video = videoRef.value
  if (!video) return
  video.playbackRate = rate
  playbackRate.value = rate
  savePlayerPrefs()
}

/**
 * 切换清晰度。
 *
 * @param level -1 表示自动（HLS 按带宽自适应）；其余为 levels 下标。
 *   注意用 currentLevel 而非 nextLevel：nextLevel 只影响"下一段"，
 *   遇到已经缓冲好的片段不会立刻生效，用户会觉得"点了没反应"。
 */
function switchQuality(level: number) {
  if (!hls) return
  hls.currentLevel = level
  selectedLevel.value = level
  savePlayerPrefs()
}

/** 把 hls.levels 转成可选档位（高度去重、从高到低） */
function buildQualityLevels() {
  if (!hls) return
  const levels = (hls as any)?.levels || []
  const seen = new Set<number>()
  const list: QualityLevel[] = []
  levels.forEach((lv: any, i: number) => {
    const h = lv?.height
    if (!h || seen.has(h)) return
    seen.add(h)
    list.push({ index: i, label: formatQualityLabel(h), height: h })
  })
  list.sort((a, b) => b.height - a.height)
  qualityLevels.value = list
}

function formatQualityLabel(h: number) {
  if (h >= 2160) return '4K'
  if (h >= 1080) return '1080p'
  if (h >= 720) return '720p'
  if (h >= 480) return '480p'
  return `${h}p`
}

function switchSubtitleTrack(index: number) {
  const video = videoRef.value
  if (!video) return
  // 移除所有旧轨道
  for (let i = video.textTracks.length - 1; i >= 0; i--) {
    video.textTracks[i].mode = 'hidden'
  }
  activeSubtitleIndex.value = index
  if (index < 0 || !subtitleTracks.value[index]) return
  // 通过 fetch 加载 vtt 并用 TextTrack API 或添加 track 元素
  const sub = subtitleTracks.value[index]
  // 动态创建 track 元素
  let trackEl = video.querySelector(`#sub-track-${index}`) as HTMLTrackElement | null
  if (!trackEl) {
    trackEl = document.createElement('track') as HTMLTrackElement
    trackEl.id = `sub-track-${index}`
    trackEl.kind = 'subtitles'
    trackEl.label = sub.label
    trackEl.srclang = sub.srclang || sub.language || 'zh'
    trackEl.src = sub.url
    video.appendChild(trackEl)
    trackEl.addEventListener('load', () => {
      if (trackEl?.track) trackEl.track.mode = 'showing'
    })
    trackEl.addEventListener('error', () => {
      console.warn(`字幕加载失败: ${sub.label}`)
    })
  } else {
    if (trackEl.track) trackEl.track.mode = 'showing'
  }
}

/** 从后端拉取字幕列表 */
async function loadSubtitleTracks() {
  if (!props.md5) return
  try {
    const token = localStorage.getItem('weiziUserToken') || ''
    const resp = await fetch(`${API_BASE}/user/media/playback/options?movieMd5=${props.md5}`, {
      headers: { 'Weizi-User-Authorization': token }
    })
    if (!resp.ok) return
    const data = await resp.json()
    const subs = data.data?.subtitleTracks || []
    if (Array.isArray(subs) && subs.length > 0) {
      subtitleTracks.value = subs.map((s: any) => ({
        label: s.title || s.language || `字幕 ${s.srclang || ''}`,
        language: s.language || '',
        url: s.url || '',
        srclang: s.srclang || s.language || 'zh'
      }))
      showControls.value = true
    }
  } catch (e) {
    // 字幕加载失败不阻塞播放
  }
}

function initPlayer() {
  const video = videoRef.value
  if (!video || !props.md5) return

  if (Hls.isSupported()) {
    hls = new Hls({
      lowLatencyMode: false,
      liveSyncDurationCount: 3,
      backBufferLength: 30,
      maxBufferLength: 30,
      enableWorker: true,
      xhrSetup: (xhr: XMLHttpRequest) => {
        const token = localStorage.getItem('weiziUserToken') || ''
        if (token) xhr.setRequestHeader('Weizi-User-Authorization', token)
        try {
          const raw = localStorage.getItem('weizi-user')
          if (raw) {
            const parsed = JSON.parse(raw)
            const isVip = parsed?.userInfo?.isVip === true
            if (isVip) xhr.setRequestHeader('Weizi-User-Vip', 'true')
          }
        } catch (e) {}
      }
    })
    hls.loadSource(masterUrl.value)
    hls.attachMedia(video)
    hls.on(Hls.Events.ERROR, (_evt: any, data: any) => {
      const fatal = data?.fatal ?? data?.details?.fatal
      if (data?.details?.response?.code === 403) {
        emit('access-denied')
      }
      if (fatal) {
        showError.value = true
        errorMessage.value = '视频加载失败，请稍后重试'
      }
    })
    hls.on(Hls.Events.AUDIO_TRACKS_UPDATED, () => {
      const list = (hls as any)?.audioTracks || []
      if (list.length > 0) {
        audioTracks.value = list.map(
          (at: any) =>
            ({
              label: at.lang || at.name || `音轨${at.id + 1}`,
              uri: at.url || ''
            }) as TrackItem
        )
        showControls.value = true
      }
    })
    hls.on(Hls.Events.MANIFEST_PARSED, () => {
      buildQualityLevels()
      // 恢复上次的清晰度选择。若用户此前选了某档但本片没有该高度，就退回自动。
      if (savedHeight > 0) {
        const target = qualityLevels.value.find(q => q.height === savedHeight)
        if (target) {
          hls!.currentLevel = target.index
          selectedLevel.value = target.index
        }
      }
    })
    hls.on(Hls.Events.LEVEL_SWITCHED, (_evt: any, data: any) => {
      const level = hls?.levels[data?.level]
      if (level) {
        currentQuality.value = formatQualityLabel(level.height)
        // 用户没有手动锁档时，保持下拉显示"自动"
        if (selectedLevel.value < 0) {
          selectedLevel.value = -1
        }
      }
    })
  } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
    video.src = masterUrl.value
  }

  loadThumbnails()
  loadSubtitleTracks()

  // 应用播放偏好：倍速与音量必须在元数据就绪后再设，
  // 否则会被浏览器/HLS 的初始默认值覆盖，表现为"设了没生效"
  applyPlayerPrefs()

  // 续播：从观看历史恢复进度
  applyResume()
}

/** 把倍速、音量、静音应用到 <video> 元素 */
function applyPlayerPrefs() {
  const video = videoRef.value
  if (!video) return
  video.playbackRate = playbackRate.value
  video.volume = savedVolume.value
  video.muted = savedMuted.value
}

/** 音量/静音变化时记住，下次打开沿用 */
function onVolumeChange() {
  savePlayerPrefs()
}

// ---------- 键盘快捷键 ----------
/**
 * 快捷键：空格播放/暂停、←→ 快退/快进 10 秒、↑↓ 音量、F 全屏、M 静音。
 *
 * 两个必要的防误触：
 * 1) 焦点在输入框（弹幕发送框）时不响应，否则打字会触发播放/暂停；
 * 2) 播放器不可见（例如页面已切走）时不响应。
 */
function onKeyDown(e: KeyboardEvent) {
  const target = e.target as HTMLElement | null
  const tag = target?.tagName
  if (tag === 'INPUT' || tag === 'TEXTAREA' || target?.isContentEditable) return

  const video = videoRef.value
  if (!video) return

  switch (e.key) {
    case ' ':
    case 'k':
      e.preventDefault()
      if (video.paused) video.play().catch(() => {})
      else video.pause()
      break
    case 'ArrowLeft':
      e.preventDefault()
      video.currentTime = Math.max(0, video.currentTime - 10)
      break
    case 'ArrowRight':
      e.preventDefault()
      video.currentTime = Math.min(video.duration || 0, video.currentTime + 10)
      break
    case 'ArrowUp':
      e.preventDefault()
      video.volume = Math.min(1, Math.round((video.volume + 0.1) * 10) / 10)
      break
    case 'ArrowDown':
      e.preventDefault()
      video.volume = Math.max(0, Math.round((video.volume - 0.1) * 10) / 10)
      break
    case 'f':
    case 'F':
      e.preventDefault()
      toggleFullscreen()
      break
    case 'm':
    case 'M':
      e.preventDefault()
      video.muted = !video.muted
      break
    default:
      break
  }
}

function toggleFullscreen() {
  const el = player.value
  if (!el) return
  if (document.fullscreenElement) {
    document.exitFullscreen().catch(() => {})
  } else {
    el.requestFullscreen().catch(() => {})
  }
}

/**
 * 跳到上次观看位置。
 *
 * <p><b>为什么单独抽成函数并要 watch：</b>
 * resumeSeconds 是父组件（播放页）异步查接口拿到的，而 initPlayer() 在
 * onMounted 里同步执行——等接口返回时播放器早就初始化完了。
 * 如果只在这里处理一次，resumeSeconds 那时还是 0，续播永远不会生效，
 * 表现就是"首页显示看到 60%，点进去却从头开始"。
 */
let hasResumed = false
function applyResume() {
  const target = props.resumeSeconds
  if (hasResumed || !target || target <= 0) return

  const v = videoRef.value
  if (!v) return

  const resumeTo = () => {
    const cur = videoRef.value
    if (!cur) return
    // 只在还没真正播放时跳转：若用户已经自己拖过进度或看了一会儿，
    // 再把他拉回历史位置会很突兀（用 < 1 秒而不是 === 0，兼容刚开始缓冲的几帧）
    if (cur.currentTime < 1) {
      cur.currentTime = target
      seekDanmaku(target)
      hasResumed = true
    }
  }

  if (v.readyState >= 1) {
    resumeTo()
  } else {
    v.addEventListener('loadedmetadata', resumeTo, { once: true })
  }
}

// 监听续播秒数：父组件是异步拿到的，很可能晚于 initPlayer，
// 靠这个 watch 补上"拿到之后"的那一次跳转
watch(
  () => props.resumeSeconds,
  () => applyResume()
)

watch(
  () => props.md5,
  () => {
    destroyHls()
    isPausedManually.value = false
    showError.value = false
    audioTracks.value = []
    subtitleTracks.value = []
    activeAudioIndex.value = 0
    activeSubtitleIndex.value = -1
    showControls.value = false
    currentQuality.value = ''
    // 换片了，允许新片再续播一次
    hasResumed = false
    nextTick(() => initPlayer())
  }
)

onMounted(() => {
  loadDanmakuSettings()
  loadPlayerPrefs()
  initPlayer()
  if (props.danmakuEnabled) loadDanmaku()
  if (props.autoplay) videoRef.value?.play().catch(() => {})
  // 快捷键与音量持久化挂在 document / video 上，卸载时必须成对移除，
  // 否则离开播放页后快捷键仍然生效，会干扰其它页面
  document.addEventListener('keydown', onKeyDown)
  videoRef.value?.addEventListener('volumechange', onVolumeChange)
})
onBeforeUnmount(() => {
  flushHistoryProgress()
  document.removeEventListener('keydown', onKeyDown)
  videoRef.value?.removeEventListener('volumechange', onVolumeChange)
  destroyHls()
})

defineExpose({
  play: () => videoRef.value?.play().catch(() => {}),
  pause: () => videoRef.value?.pause(),
  seek: (t: number) => {
    if (videoRef.value) videoRef.value.currentTime = t
    seekDanmaku(t)
  },
  /** 重新加载弹幕（外部新增弹幕后可调用） */
  reloadDanmaku: () => loadDanmaku()
})
</script>

<style scoped lang="scss">
.re-media-track-player {
  width: 100%;
  background: #000;
  border-radius: 8px;
  overflow: hidden;
}
.re-media-track-player-video {
  position: relative;
  width: 100%;
  aspect-ratio: 16 / 9;
  background: #000;
}
.re-media-wrap {
  position: relative;
  width: 100%;
  height: 100%;
}
.re-media-video {
  width: 100%;
  height: 100%;
  display: block;
  background: #000;
}
.re-media-loading {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
  pointer-events: none;
  z-index: 10;
}
.re-media-spinner {
  width: 42px;
  height: 42px;
  border: 4px solid rgba(255, 255, 255, 0.25);
  border-top-color: #fff;
  border-radius: 50%;
  animation: re-spin 0.8s linear infinite;
}
@keyframes re-spin {
  to {
    transform: rotate(360deg);
  }
}
.re-media-error {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: rgba(0, 0, 0, 0.6);
  color: #fff;
  z-index: 20;
}
.re-media-retry {
  padding: 6px 18px;
  border: none;
  border-radius: 4px;
  background: #fb7299;
  color: #fff;
  cursor: pointer;
}
.thumb-preview {
  position: absolute;
  z-index: 15;
  pointer-events: none;
  border: 2px solid rgba(255, 255, 255, 0.9);
  border-radius: 4px;
  overflow: hidden;
  background: #000;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.5);
}
.thumb-img {
  display: block;
}
.thumb-time {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  text-align: center;
  font-size: 12px;
  color: #fff;
  background: rgba(0, 0, 0, 0.6);
  padding: 2px 0;
}

/* 控制栏：音轨 / 字幕 / 分辨率 */
.re-media-controls-bar {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 8px 14px;
  background: linear-gradient(to top, rgba(0,0,0,0.75), transparent);
  backdrop-filter: blur(4px);
  flex-wrap: wrap;
}
.re-media-control-group {
  display: flex;
  align-items: center;
  gap: 6px;
}
.re-media-control-label {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.75);
  white-space: nowrap;
}
.re-media-select {
  padding: 3px 8px;
  border: 1px solid rgba(255, 255, 255, 0.25);
  border-radius: 4px;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 12px;
  cursor: pointer;
  outline: none;
  transition: border-color 0.2s;
  &:hover, &:focus {
    border-color: #fb7299;
  }
  option {
    background: #1a1a2e;
    color: #fff;
  }
}
.re-media-quality-badge {
  margin-left: auto;
  padding: 2px 10px;
  border: 1px solid rgba(255, 255, 255, 0.2);
  border-radius: 10px;
  background: rgba(251, 114, 153, 0.15);
  color: #fb7299;
  font-size: 11px;
  font-weight: 600;
  white-space: nowrap;
}

/* ====== 弹幕发送栏 ====== */
.danmaku-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: #1a1a1a;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  flex-wrap: wrap;
}
.dm-btn {
  padding: 5px 12px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  color: rgba(255, 255, 255, 0.8);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
  white-space: nowrap;
  &:hover {
    background: rgba(255, 255, 255, 0.12);
    border-color: rgba(255, 255, 255, 0.3);
  }
}
.dm-toggle {
  &.is-off {
    color: rgba(255, 255, 255, 0.35);
    border-color: rgba(255, 255, 255, 0.1);
  }
}
.dm-mode-group {
  display: flex;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 4px;
  overflow: hidden;
}
.dm-mode-btn {
  padding: 5px 10px;
  border: none;
  background: transparent;
  color: rgba(255, 255, 255, 0.6);
  font-size: 12px;
  cursor: pointer;
  transition: all 0.2s;
  &:hover {
    background: rgba(255, 255, 255, 0.08);
  }
  &.is-active {
    background: #fb7299;
    color: #fff;
  }
}
.dm-color-group {
  display: flex;
  gap: 3px;
  flex-wrap: wrap;
  max-width: 150px;
}
.dm-color-btn {
  width: 16px;
  height: 16px;
  border: 2px solid transparent;
  border-radius: 3px;
  cursor: pointer;
  padding: 0;
  transition: transform 0.15s;
  &:hover {
    transform: scale(1.15);
  }
  &.is-active {
    border-color: #fff;
    box-shadow: 0 0 0 1px rgba(0, 0, 0, 0.6);
  }
}
.dm-select {
  padding: 5px 6px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  color: rgba(255, 255, 255, 0.8);
  font-size: 12px;
  cursor: pointer;
  outline: none;
  option {
    background: #1a1a1a;
  }
}
.dm-input {
  flex: 1;
  min-width: 180px;
  padding: 6px 12px;
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  color: #fff;
  font-size: 13px;
  outline: none;
  transition: border-color 0.2s;
  &::placeholder {
    color: rgba(255, 255, 255, 0.35);
  }
  &:focus {
    border-color: #fb7299;
  }
}
.dm-counter {
  font-size: 11px;
  color: rgba(255, 255, 255, 0.35);
  white-space: nowrap;
}
.dm-send {
  background: #fb7299;
  border-color: #fb7299;
  color: #fff;
  font-weight: 600;
  &:hover:not(:disabled) {
    background: #fc8bab;
    border-color: #fc8bab;
  }
  &:disabled {
    opacity: 0.45;
    cursor: not-allowed;
  }
}
.dm-settings {
  padding: 5px 9px;
  font-size: 14px;
}
.dm-settings-panel {
  .dm-setting-row {
    display: flex;
    align-items: center;
    gap: 8px;
    margin-bottom: 10px;
    font-size: 13px;
    color: #333;
    input[type='range'] {
      flex: 1;
      cursor: pointer;
    }
  }
  .dm-val {
    width: 40px;
    text-align: right;
    font-size: 12px;
    color: #888;
  }
  .dm-setting-tip {
    font-size: 12px;
    color: #999;
    text-align: center;
    padding-top: 6px;
    border-top: 1px solid #eee;
  }
}
</style>
