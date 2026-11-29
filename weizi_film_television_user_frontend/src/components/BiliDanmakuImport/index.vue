<template>
  <el-dialog
    v-model="visible"
    title="从B站导入弹幕"
    width="520px"
    :close-on-click-modal="false"
    append-to-body
  >
    <!-- 第一步：输入 BV 号 / 链接 -->
    <div class="import-step">
      <div class="field-label">B站视频链接或 BV 号</div>
      <div class="input-row">
        <el-input
          v-model="bvInput"
          placeholder="例如 https://www.bilibili.com/video/BV1xxxx 或 BV1xxxx"
          clearable
          @keyup.enter="doSearch"
        />
        <el-button
          type="primary"
          :loading="searching"
          :disabled="!bvInput.trim()"
          @click="doSearch"
        >查询</el-button>
      </div>
      <div class="field-tip">
        在B站找到对应影片（或某一集），复制地址栏链接粘贴到这里即可。
      </div>
    </div>

    <!-- 第二步：确认视频信息 -->
    <div v-if="videoInfo" class="video-confirm">
      <div class="video-card">
        <img v-if="videoInfo.pic" :src="videoInfo.pic" class="video-pic" referrerpolicy="no-referrer" />
        <div class="video-meta">
          <div class="video-title">{{ videoInfo.title }}</div>
          <div class="video-sub">时长 {{ formatDuration(videoInfo.duration) }}</div>
        </div>
      </div>

      <el-form label-position="top" class="import-form">
        <!-- 多P时选择分P -->
        <el-form-item v-if="videoInfo.pages.length > 1" label="选择分P">
          <el-select v-model="selectedPage" style="width: 100%">
            <el-option
              v-for="p in videoInfo.pages"
              :key="p.page"
              :value="p.page"
              :label="`P${p.page} ${p.part}（${formatDuration(p.duration)}）`"
            />
          </el-select>
        </el-form-item>

        <el-form-item label="时间偏移（秒，可负）">
          <div class="offset-row">
            <el-input-number v-model="offsetSeconds" :step="1" :min="-600" :max="600" />
            <div class="offset-tip">
              B站版本与本地片源的片头可能不一致：弹幕整体偏早填正数，偏晚填负数。
            </div>
          </div>
        </el-form-item>
      </el-form>
    </div>

    <!-- 查询失败提示 -->
    <el-alert
      v-if="errorMsg"
      type="error"
      :title="errorMsg"
      :closable="false"
      show-icon
      style="margin-top: 12px"
    />

    <template #footer>
      <el-button @click="visible = false">关闭</el-button>
      <el-button
        v-if="videoInfo"
        type="primary"
        :loading="importing"
        @click="doImport"
      >
        {{ importing ? '导入中…' : `导入到本片` }}
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
/**
 * 从B站导入弹幕（对话框组件）。
 *
 * 使用场景：本地影片没有弹幕，但B站上同一部片有大量弹幕——
 * 把它们导入进来，一个人在家看也有"一群人一起看"的氛围。
 *
 * 交互流程（两步，防呆）：
 * 1. 粘贴B站链接/BV号 → 点"查询" → 展示视频标题与封面，
 *    让用户确认"找对了片"（否则导错了弹幕会完全对不上）；
 * 2. 确认后导入。支持时间偏移（片头差异校准）与多P选择。
 *
 * 重复导入安全性：replace 默认开启——校准偏移后重新导入会先清掉
 * 上一次导入的B站弹幕，不会越导越多；用户自己发的弹幕不受影响。
 */
import { ref, computed, watch } from 'vue'
import { ElMessage } from 'element-plus'
import {
  searchBiliVideo,
  importBiliDanmaku,
  type BiliVideoInfo
} from '@/api/danmaku'

const props = defineProps<{
  modelValue: boolean
  movieMd5: string
  contentId?: number | null
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void
  (e: 'imported', count: number): void
}>()

// 双向绑定 visible（el-dialog v-model）
const visible = computed({
  get: () => props.modelValue,
  set: (v: boolean) => emit('update:modelValue', v)
})

const bvInput = ref('')
const searching = ref(false)
const videoInfo = ref<BiliVideoInfo | null>(null)
const selectedPage = ref(1)
const offsetSeconds = ref(0)
const importing = ref(false)
const errorMsg = ref('')

// 每次打开重置状态（上次查询残留的信息容易误导）
watch(visible, (v) => {
  if (v) {
    videoInfo.value = null
    errorMsg.value = ''
    selectedPage.value = 1
    offsetSeconds.value = 0
  }
})

async function doSearch() {
  const bv = bvInput.value.trim()
  if (!bv) return

  searching.value = true
  errorMsg.value = ''
  videoInfo.value = null

  try {
    const res: any = await searchBiliVideo(bv)
    const data = res?.data
    if (res?.code === 200 && data?.title) {
      videoInfo.value = data
      // 链接里带的 ?p= 会被后端解析为默认分P
      if (data.defaultPage > 1) {
        selectedPage.value = data.defaultPage
      }
    } else {
      errorMsg.value = res?.msg || '未找到该视频，请检查链接是否正确'
    }
  } catch (e: any) {
    errorMsg.value = e?.message || '查询失败，请检查网络'
  } finally {
    searching.value = false
  }
}

async function doImport() {
  const info = videoInfo.value
  if (!info) return

  importing.value = true
  try {
    const res: any = await importBiliDanmaku({
      bv: info.bvid,
      page: selectedPage.value,
      contentId: props.contentId ?? null,
      movieMd5: props.movieMd5,
      offsetMs: Math.round(offsetSeconds.value * 1000),
      replace: true
    })

    if (res?.code === 200) {
      ElMessage.success(res.msg || '导入成功')
      emit('imported', Number(res.data) || 0)
      visible.value = false
    } else {
      errorMsg.value = res?.msg || '导入失败'
    }
  } catch (e: any) {
    errorMsg.value = e?.message || '导入失败，请稍后重试'
  } finally {
    importing.value = false
  }
}

function formatDuration(sec: number): string {
  if (!sec || sec <= 0) return '-'
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = sec % 60
  if (h > 0) return `${h}小时${m}分`
  if (m > 0) return `${m}分${s}秒`
  return `${s}秒`
}
</script>

<style lang="scss" scoped>
.import-step {
  .field-label {
    font-size: 14px;
    color: var(--wz-text-primary, #eee);
    margin-bottom: 8px;
  }
  .input-row {
    display: flex;
    gap: 10px;
  }
  .field-tip {
    margin-top: 8px;
    font-size: 12px;
    color: var(--wz-text-placeholder, #999);
    line-height: 1.5;
  }
}

.video-confirm {
  margin-top: 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  padding-top: 16px;
}

.video-card {
  display: flex;
  gap: 12px;
  align-items: center;

  .video-pic {
    width: 120px;
    height: 68px;
    object-fit: cover;
    border-radius: 6px;
    background: #333;
  }

  .video-title {
    font-size: 14px;
    font-weight: 600;
    color: var(--wz-text-primary, #eee);
    line-height: 1.5;
    display: -webkit-box;
    -webkit-line-clamp: 2;
    -webkit-box-orient: vertical;
    overflow: hidden;
  }

  .video-sub {
    margin-top: 6px;
    font-size: 12px;
    color: var(--wz-text-placeholder, #999);
  }
}

.import-form {
  margin-top: 12px;
}

.offset-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
  width: 100%;

  .offset-tip {
    font-size: 12px;
    color: var(--wz-text-placeholder, #999);
    line-height: 1.5;
  }
}
</style>
