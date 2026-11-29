<template>
  <div class="play-page">
    <div class="play-header">
      <el-button text :icon="ArrowLeft" @click="goBack">返回</el-button>
      <span class="play-title">{{ name }}</span>
      <span v-if="isVipMovie" class="vip-tag">VIP</span>
    </div>

    <div class="play-container">
      <ReMediaTrackPlayer
        :md5="movieMd5"
        :poster="poster"
        :preview-seconds="previewSeconds"
        :resume-seconds="resumeSeconds"
        @preview-end="onPreviewEnd"
        @access-denied="onAccessDenied"
      />

      <!-- 试看结束后的门控墙（所有人先免费试看，之后按影片类型门控） -->
      <div v-if="afterPreview" class="login-wall">
        <el-icon :size="48" class="wall-icon"><Lock /></el-icon>
        <h2>{{ afterPreview === 'vip' ? '该影片为 VIP 专享' : '登录后观看完整影片' }}</h2>
        <p v-if="afterPreview === 'vip'">试看已结束，开通 VIP 后可观看本片全集。</p>
        <p v-else>试看已结束，登录后即可观看完整内容。</p>
        <el-button
          v-if="afterPreview !== 'vip'"
          type="primary"
          size="large"
          @click="goLogin"
        >立即登录</el-button>
        <!-- 家庭自用站点没有支付/开通渠道，原先"开通 VIP"会跳到个人中心
             而那里并没有开通入口，等于把人引到死路。改为明确告知处理方式。 -->
        <p v-else class="vip-hint">需要管理员在后台为你开通会员权限。</p>
      </div>
    </div>

    <div class="play-meta">
      <span v-if="resolution" class="meta-chip">{{ resolution }}</span>
      <span v-if="audioCount > 0" class="meta-chip">🎵 {{ audioCount }} 条音轨</span>
      <span v-if="subtitleCount > 0" class="meta-chip">💬 {{ subtitleCount }} 组字幕</span>
    </div>
    <p class="play-tip">提示：播放器下方可切换音轨 / 字幕；拖动进度条可预览画面缩略图。</p>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Lock } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import ReMediaTrackPlayer from '@/components/ReMediaTrackPlayer/index.vue'
import { getHistoryProgress } from '@/api/interaction'

const API_BASE = import.meta.env.VITE_APP_BASE_API || ''

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const movieMd5 = computed(() => route.params.movieMd5 as string)
const name = computed(() => (route.query.name as string) || '')
const poster = computed(() => (route.query.poster as string) || '')
const isVipMovie = computed(() => route.query.vip === 'true')
// 来源页可能透传 movieId（首页/搜索页会带），用于返回详情页时免一次反查
const movieId = computed(() => {
  const raw = route.query.id
  const n = Number(raw)
  return raw && Number.isFinite(n) && n > 0 ? n : null
})
const userVip = computed(() => !!userStore.userInfo?.isVip)

// 播放元数据（分辨率/音轨/字幕）
const resolution = ref('')
const audioCount = ref(0)
const subtitleCount = ref(0)

// 续播进度（秒）
const resumeSeconds = ref(0)

// 拥有完整观看权限：VIP 用户任意影片；或已登录用户观看免费影片。
// 未获得完整权限的用户，统一免费试看前 5 分钟（贴合主流视频网站）。
const entitled = computed(() => userVip.value || (!isVipMovie.value && userStore.isLogin))
const previewSeconds = computed(() => (entitled.value ? 0 : 300))

// 试看结束后展示的门控墙类型：login=需登录；vip=需开通VIP
const afterPreview = ref<null | 'login' | 'vip'>(null)
function onPreviewEnd() {
  if (isVipMovie.value && userStore.isLogin && !userVip.value) {
    afterPreview.value = 'vip'
  } else {
    afterPreview.value = 'login'
  }
}

function onAccessDenied() {
  // 兜底：理论上通用试看不会触发 403，保留以便后续接入真实鉴权
  afterPreview.value = isVipMovie.value ? 'vip' : 'login'
}

function goLogin() {
  router.push({
    path: '/login',
    query: {
      redirect: `/play/${movieMd5.value}?name=${encodeURIComponent(name.value)}&poster=${encodeURIComponent(poster.value)}&vip=${isVipMovie.value}`
    }
  })
}

function goBack() {
  router.push({
    path: `/detail/${movieMd5.value}`,
    // 带上 id 便于详情页直接按 movieId 取详情；即使缺失，详情页也会按 movieMd5 兜底
    query: {
      name: name.value,
      poster: poster.value,
      vip: String(isVipMovie.value),
      ...(movieId.value ? { id: String(movieId.value) } : {})
    }
  })
}

onMounted(async () => {
  if (!movieMd5.value) return
  try {
    const token = localStorage.getItem('weiziUserToken') || ''
    const resp = await fetch(`${API_BASE}/user/media/playback/options?movieMd5=${movieMd5.value}`, {
      headers: { 'Weizi-User-Authorization': token }
    })
    if (!resp.ok) return
    const data = await resp.json()
    const opt = data.data || {}
    if (opt.maxSourceResolution) resolution.value = opt.maxSourceResolution
    if (Array.isArray(opt.audioTracks)) audioCount.value = opt.audioTracks.length
    if (Array.isArray(opt.subtitleTracks)) subtitleCount.value = opt.subtitleTracks.length
  } catch (e) { /* 非必须 */ }

  // 查询历史进度用于续播（仅登录用户）
  if (userStore.isLogin && movieMd5.value) {
    try {
      const res: any = await getHistoryProgress(movieMd5.value)
      if (res?.data?.code === 200 && res.data.data) {
        const d = res.data.data
        const cur = Number(d.progressSeconds) || 0
        const dur = Number(d.durationSeconds) || 0
        // 阈值必须与后端"继续观看"一致（后端用 95%）。
        // 若这里用更宽松的判定（例如差 30 秒才算看完），会出现矛盾：
        // 续播列表里已经没有这部片了，直接播放却从片尾附近开始——
        // 用户本意是重看，结果一打开就是演职员表。
        const FINISH_PERCENT = 95
        const finished = dur > 0 && (cur * 100) / dur >= FINISH_PERCENT
        if (cur > 10 && (dur <= 0 || !finished)) {
          resumeSeconds.value = cur
        }
      }
    } catch (e) { /* 非必须 */ }
  }
})
</script>

<style scoped lang="scss">
.play-page {
  padding: 20px 32px 40px;
  max-width: 1100px;
  margin: 0 auto;
}
.play-header {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 14px;
  color: #fff;
}
.play-title {
  font-size: 18px;
  font-weight: 600;
}
.vip-tag {
  background: #ff650f;
  color: #fff;
  font-size: 12px;
  padding: 2px 8px;
  border-radius: 4px;
}
.play-container {
  position: relative;
}
/* 移动端：去掉留白让播放器尽量大；标题过长时省略，避免把头部撑高 */
@media (max-width: 768px) {
  .play-page {
    padding: 10px 10px 28px;
  }
  .play-header {
    gap: 8px;
    margin-bottom: 10px;
  }
  .play-title {
    font-size: 15px;
    flex: 1;
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
.vip-hint {
  margin: 4px 0 0;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.6);
}
.play-tip {
  margin-top: 12px;
  color: rgba(255, 255, 255, 0.55);
  font-size: 13px;
}
.login-wall {
  position: absolute;
  inset: 0;
  min-height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  color: #fff;
  text-align: center;
  background: rgba(0, 0, 0, 0.72);
  border-radius: 8px;
}
.wall-icon {
  color: #ff9800;
}
.login-wall h2 {
  margin: 0;
}
.login-wall p {
  margin: 0;
  color: rgba(255, 255, 255, 0.6);
}
.play-meta {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 10px;
}
.meta-chip {
  padding: 3px 12px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 14px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.7);
}
</style>
