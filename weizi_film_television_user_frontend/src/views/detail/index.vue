<template>
  <div class="detail-page">
    <!-- 顶部主信息区 -->
    <div class="detail-hero">
      <div class="hero-poster">
        <el-image class="poster-img" :src="poster" fit="cover">
          <template #error>
            <img class="poster-img" src="@/assets/defaultImage/default_main_poster.jpg" alt="" />
          </template>
        </el-image>
        <!-- 分辨率标签 -->
        <div v-if="maxResolution" class="resolution-badge">{{ maxResolution }}</div>
      </div>

      <div class="hero-info">
        <div class="title-row">
          <h1 class="title">{{ name || '影片详情' }}</h1>
          <span v-if="isVip" class="vip-badge">VIP</span>
          <span v-else class="free-badge">免费</span>
        </div>

        <!-- 影片类型标签 -->
        <div v-if="genreNames.length > 0" class="genre-row">
          <span
            v-for="(g, gi) in genreNames"
            :key="'genre' + gi"
            class="genre-tag"
          >{{ g }}</span>
        </div>

        <p class="desc">{{ description || '暂无简介' }}</p>

        <!-- 元信息行 -->
        <!-- 评分：可交互打分，未登录提示登录 -->
        <div class="rating-row">
          <RatingStars :movie-md5="movieMd5" @change="onRatingChange" />
        </div>

        <div class="meta-row">
          <span v-if="fileType" class="meta-tag">格式: {{ fileType.toUpperCase() }}</span>
          <span v-if="fileSizeFormatted" class="meta-tag">大小: {{ fileSizeFormatted }}</span>
          <span v-if="audioCount > 0" class="meta-tag">音轨: {{ audioCount }} 条</span>
          <span v-if="subtitleCount > 0" class="meta-tag">字幕: {{ subtitleCount }} 组</span>
        </div>

        <div class="actions">
          <el-button type="primary" size="large" @click="goPlay">
            <el-icon><VideoPlay /></el-icon>&nbsp;{{ isVip ? '免费试看' : '立即播放' }}
          </el-button>
          <!-- 收藏：未登录时引导登录 -->
          <el-button
            size="large"
            :type="favored ? 'warning' : 'default'"
            @click="toggleFavorite"
          >
            <el-icon><StarFilled v-if="favored" /><Star v-else /></el-icon>
            &nbsp;{{ favored ? '已收藏' : '收藏' }}
          </el-button>
          <!-- 从B站导入弹幕：本地片没有弹幕，导入同款片的B站弹幕后观看更有氛围 -->
          <el-button size="large" @click="showBiliImport = true">
            <el-icon><ChatLineSquare /></el-icon>&nbsp;导入弹幕
            <span v-if="danmakuCount > 0" class="dm-count">{{ danmakuCount }}</span>
          </el-button>
        </div>

        <p v-if="isVip && !isUserVip" class="tip">VIP 专享影片：可免费试看前 5 分钟，开通 VIP 后观看全集。</p>
        <p v-else-if="isVip && isUserVip" class="tip ok">您已是 VIP 会员，可观看完整内容。</p>
        <p v-else class="tip ok">免费影片，登录后观看完整内容。</p>
      </div>
    </div>

    <!-- 副海报 / 图集轮播 -->
    <section v-if="galleryImages.length > 0" class="detail-section">
      <h2 class="section-title">
        <el-icon><PictureFilled /></el-icon>&nbsp;剧照 / 图集
      </h2>
      <div class="gallery-scroll">
        <div
          v-for="(img, idx) in galleryImages"
          :key="'g' + idx"
          class="gallery-item"
          @click="showGalleryPreview(idx)"
        >
          <el-image :src="img" fit="cover" lazy>
            <template #placeholder><div class="gallery-placeholder"></div></template>
            <template #error><div class="gallery-placeholder"></div></template>
          </el-image>
        </div>
      </div>
    </section>

    <!-- 预告片视频区 -->
    <section v-if="trailerUrl || trailers.length > 0" class="detail-section">
      <h2 class="section-title">
        <el-icon><Film /></el-icon>&nbsp;预告片
      </h2>
      <div v-if="trailerUrl" class="trailer-main">
        <video
          ref="trailerRef"
          class="trailer-video"
          controls
          preload="metadata"
          :poster="poster"
          :src="trailerUrl"
        ></video>
      </div>
      <div v-if="trailers.length > 1" class="trailer-list">
        <div
          v-for="(t, idx) in trailers"
          :key="'t' + idx"
          class="trailer-item"
          @click="switchTrailer(t.url)"
        >
          <div class="trailer-thumb">
            <el-image :src="t.poster || poster" fit="cover">
              <template #error><div class="thumb-placeholder"></div></template>
            </el-image>
            <div class="play-overlay"><el-icon :size="36"><VideoPlay /></el-icon></div>
          </div>
          <span class="trailer-name">{{ t.name || `预告片 ${idx + 1}` }}</span>
        </div>
      </div>
    </section>

    <!-- 演职员 -->
    <section v-if="castList.length > 0" class="detail-section">
      <h2 class="section-title">
        <el-icon><UserFilled /></el-icon>&nbsp;演职员
      </h2>

      <!-- 导演/编剧等主创 -->
      <div v-if="crewList.length > 0" class="crew-row">
        <div v-for="(c, i) in crewList" :key="'c' + i" class="crew-item">
          <span class="crew-role">{{ roleLabel(c.roleType) }}</span>
          <span class="crew-name" @click="goActor(c.actorId)">{{ c.name }}</span>
        </div>
      </div>

      <!-- 演员横向滚动 -->
      <div v-if="actorCast.length > 0" class="cast-scroll">
        <div
          v-for="(a, i) in actorCast"
          :key="'a' + i"
          class="cast-card"
          @click="goActor(a.actorId)"
        >
          <div class="cast-avatar">
            <el-image v-if="a.avatarUrl" :src="a.avatarUrl" fit="cover" lazy>
              <template #error>
                <div class="cast-avatar-fallback">{{ (a.name || "?").slice(0, 1) }}</div>
              </template>
            </el-image>
            <div v-else class="cast-avatar-fallback">{{ (a.name || "?").slice(0, 1) }}</div>
          </div>
          <div class="cast-name">{{ a.name }}</div>
          <div v-if="a.characterName" class="cast-character">饰 {{ a.characterName }}</div>
        </div>
      </div>
    </section>

    <!-- 音轨与字幕信息 -->
    <section v-if="audioTracks.length > 0 || subtitleTracks.length > 0" class="detail-section">
      <h2 class="section-title">
        <el-icon><Headset /></el-icon>&nbsp;音轨与字幕
      </h2>

      <div v-if="audioTracks.length > 0" class="track-block">
        <h3 class="track-subtitle">🎵 音轨（{{ audioTracks.length }} 条）</h3>
        <div class="track-list">
          <div v-for="(at, i) in audioTracks" :key="'a' + i" class="track-chip">
            <span class="chip-lang">{{ at.language || at.srclang || '?' }}</span>
            <span class="chip-name">{{ at.title || `音轨 ${i + 1}` }}</span>
            <span v-if="at.channels" class="chip-extra">{{ at.channels }}声道</span>
          </div>
        </div>
      </div>

      <div v-if="subtitleTracks.length > 0" class="track-block">
        <h3 class="track-subtitle">💬 字幕（{{ subtitleTracks.length }} 组）</h3>
        <div class="track-list">
          <div v-for="(st, i) in subtitleTracks" :key="'s' + i" class="track-chip chip-sub">
            <span class="chip-lang">{{ st.language || st.srclang || '?' }}</span>
            <span class="chip-name">{{ st.title || `字幕 ${i + 1}` }}</span>
            <span v-if="st.isExternal" class="chip-extra tag-external">外挂</span>
            <span v-else class="chip-extra tag-embedded">内嵌</span>
          </div>
        </div>
      </div>
    </section>

    <!-- 从B站导入弹幕（对话框） -->
    <BiliDanmakuImport
      v-model="showBiliImport"
      :movie-md5="movieMd5"
      :content-id="detailContentId"
      @imported="onDanmakuImported"
    />

    <!-- 评论 -->
    <section class="detail-section">
      <h2 class="section-title">
        <el-icon><ChatDotSquare /></el-icon>&nbsp;评论
        <span v-if="commentCount > 0" class="section-count">{{ commentCount }}</span>
      </h2>
      <CommentSection :movie-md5="movieMd5" @count-change="commentCount = $event" />
    </section>

    <!-- 相关推荐：详情页此前看完只有一个出口，补上这里让家人能顺着继续找片 -->
    <section v-if="similarList.length" class="detail-section">
      <h2 class="section-title">
        <el-icon><Film /></el-icon>&nbsp;相关推荐
      </h2>
      <div class="similar-grid">
        <div
          v-for="item in similarList"
          :key="item.movieMd5"
          class="similar-card"
          @click="goSimilar(item)"
        >
          <div class="similar-poster-wrap">
            <el-image :src="item.mainPoster" fit="cover" class="similar-poster" lazy>
              <template #error>
                <div class="similar-fallback">暂无海报</div>
              </template>
            </el-image>
            <span v-if="item.isVip" class="corner-vip">VIP</span>
            <div class="similar-mask"><span class="similar-play">▶</span></div>
          </div>
          <div class="similar-name" :title="item.movieName">{{ item.movieName }}</div>
        </div>
      </div>
    </section>

    <!-- 图集预览弹窗 -->
    <el-dialog v-model="galleryDialogVisible" title="剧照预览" width="80%" top="5vh">
      <el-carousel :initial-index="galleryPreviewIndex" indicator-position="outside" :autoplay="false" height="70vh">
        <el-carousel-item v-for="(img, idx) in galleryImages" :key="'dp' + idx">
          <el-image :src="img" fit="contain" style="width:100%;height:100%">
            <template #error><div class="dialog-error">图片加载失败</div></template>
          </el-image>
        </el-carousel-item>
      </el-carousel>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  VideoPlay,
  PictureFilled,
  Film,
  Headset,
  UserFilled,
  Star,
  StarFilled,
  ChatDotSquare,
  ChatLineSquare
} from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { getMovieDetail, getMovieDetailByMd5, getSimilarMovies } from '@/api/movie'
import { getContentActors, type ActorInfo } from '@/api/actor'
import RatingStars from '@/components/RatingStars/index.vue'
import CommentSection from '@/components/CommentSection/index.vue'
import BiliDanmakuImport from '@/components/BiliDanmakuImport/index.vue'
import { getDanmakuCount } from '@/api/danmaku'
import { checkFavorite as checkFavoriteApi, toggleFavorite as toggleFavoriteApi } from '@/api/interaction'

const API_BASE = import.meta.env.VITE_APP_BASE_API || ''

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const movieMd5 = computed(() => route.params.movieMd5 as string)
const name = ref((route.query.name as string) || '')
const poster = ref((route.query.poster as string) || '')
const isVip = ref(route.query.vip === 'true')
const movieId = ref<number | null>(route.query.id ? Number(route.query.id) : null)

const description = ref('')
const isUserVip = computed(() => !!userStore.userInfo?.isVip)

// ---------- 影片类型 ----------
const genreNames = ref<string[]>([])

// ---------- 图集 ----------
const galleryImages = ref<string[]>([])
const galleryDialogVisible = ref(false)
const galleryPreviewIndex = ref(0)
function showGalleryPreview(idx: number) {
  galleryPreviewIndex.value = idx
  galleryDialogVisible.value = true
}

// ---------- 预告片 ----------
const trailerUrl = ref('')
const trailerRef = ref<HTMLVideoElement | null>(null)
interface TrailerItem { url: string; name?: string; poster?: string }
const trailers = ref<TrailerItem[]>([])
function switchTrailer(url: string) {
  if (!url) return
  trailerUrl.value = url
  // 切换后自动播放
  setTimeout(() => {
    if (trailerRef.value) {
      trailerRef.value.load()
      trailerRef.value.play().catch(() => {})
    }
  }, 100)
}

// ---------- 演职员 ----------
const castList = ref<ActorInfo[]>([])
/** 主创（导演/编剧/制片等非演员身份） */
const crewList = computed(() => castList.value.filter(a => a.roleType !== 'ACTOR'))
/** 演员阵容 */
const actorCast = computed(() => castList.value.filter(a => a.roleType === 'ACTOR'))

function roleLabel(role?: string) {
  switch (role) {
    case 'DIRECTOR': return '导演'
    case 'ACTOR': return '演员'
    case 'WRITER': return '编剧'
    case 'PRODUCER': return '制片'
    default: return '参与'
  }
}
function goActor(actorId?: number) {
  if (!actorId) return
  router.push(`/actor/${actorId}`)
}

async function loadCast() {
  if (!movieMd5.value) return
  try {
    const res: any = await getContentActors({ movieMd5: movieMd5.value })
    const list = res?.data?.data || []
    castList.value = Array.isArray(list) ? list : []
  } catch {
    castList.value = []
  }
}

// ---------- 音轨 / 字幕元数据 ----------
interface TrackMeta { title?: string; language?: string; srclang?: string; channels?: number }
interface SubtitleMeta extends TrackMeta { isExternal?: boolean }
const audioTracks = ref<TrackMeta[]>([])
const subtitleTracks = ref<SubtitleMeta[]>([])

// ---------- 影片元数据 ----------
const fileType = ref('')
const fileSize = ref(0)
const fileSizeFormatted = computed(() => {
  if (!fileSize.value) return ''
  const gb = fileSize.value / (1024 * 1024 * 1024)
  if (gb >= 1) return gb.toFixed(2) + ' GB'
  const mb = fileSize.value / (1024 * 1024)
  return mb.toFixed(0) + ' MB'
})
const maxResolution = ref('')
const audioCount = computed(() => audioTracks.value.length)
const subtitleCount = computed(() => subtitleTracks.value.length)

// ---------- 评分（展示与交互由 RatingStars 组件负责） ----------
const ratingScore = ref(0)
const ratingCount = ref(0)

function onRatingChange(payload: { avgScore: number; count: number }) {
  ratingScore.value = payload.avgScore
  ratingCount.value = payload.count
}

// ---------- B站弹幕导入 ----------
const showBiliImport = ref(false)
const danmakuCount = ref(0)

/** 详情接口返回的 contentId（导入弹幕要关联到内容维度） */
const detailContentId = ref<number | null>(null)

async function loadDanmakuCount() {
  try {
    const res: any = await getDanmakuCount({ movieMd5: movieMd5.value })
    if (res?.code === 200) {
      danmakuCount.value = Number(res.data) || 0
    }
  } catch {
    // 弹幕数是展示项，取不到就隐藏
  }
}

function onDanmakuImported(count: number) {
  danmakuCount.value = count
}

// ---------- 收藏 ----------
const favored = ref(false)
async function toggleFavorite() {
  if (!userStore.isLogin) {
    ElMessage.warning('请先登录后再收藏')
    router.push('/login')
    return
  }
  try {
    const res: any = await toggleFavoriteApi(movieMd5.value)
    if (res?.data?.code === 200) {
      favored.value = !favored.value
      ElMessage.success(favored.value ? '收藏成功' : '已取消收藏')
    } else {
      ElMessage.warning(res?.data?.msg || '操作失败')
    }
  } catch {
    ElMessage.error('操作失败，请稍后重试')
  }
}
async function checkFavorite() {
  if (!userStore.isLogin || !movieMd5.value) return
  try {
    const res: any = await checkFavoriteApi(movieMd5.value)
    if (res?.data?.code === 200) {
      favored.value = !!res.data.data
    }
  } catch { /* 忽略 */ }
}

// ---------- 评论 ----------
const commentCount = ref(0)

function goPlay() {
  router.push({
    path: `/play/${movieMd5.value}`,
    query: { name: name.value, poster: poster.value, vip: String(isVip.value) }
  })
}

/** 相关推荐（相似影片） */
const similarList = ref<any[]>([])

async function loadSimilar() {
  if (!movieMd5.value) return
  try {
    const res: any = await getSimilarMovies(movieMd5.value, 12)
    const data = res?.data
    if (data?.code === 200 && Array.isArray(data.data)) {
      similarList.value = data.data
    } else {
      similarList.value = []
    }
  } catch {
    // 推荐是锦上添花，失败不该影响详情页主体
    similarList.value = []
  }
}

/** 点击推荐卡片：换片后要重新加载本页全部数据，而不是只改 URL */
function goSimilar(item: any) {
  router.push({
    path: `/detail/${item.movieMd5}`,
    query: {
      name: item.movieName,
      poster: item.mainPoster,
      vip: String(!!item.isVip),
      id: item.movieId
    }
  })
  // 路由参数变了但组件会被复用（同一路由不同参数），
  // 必须手动重置并重新拉取，否则页面还显示上一部片的内容
  window.scrollTo({ top: 0, behavior: 'smooth' })
  resetAndReload()
}

function resetAndReload() {
  // 清空旧数据，避免切换过程中短暂显示上一部片的信息
  description.value = ''
  genreNames.value = []
  galleryImages.value = []
  trailerUrl.value = ''
  trailers.value = []
  ratingScore.value = 0
  ratingCount.value = 0
  similarList.value = []
  loadPlaybackOptions()
  loadDetailAndSimilar()
}

async function loadDetailAndSimilar() {
  const d = await fetchDetailData()
  if (d) {
    description.value = d.description || d.movieDescription || ''
    if (!name.value && d.movieName) name.value = d.movieName
    if (!poster.value && d.mainPoster) poster.value = d.mainPoster
    if (d.isVip != null) isVip.value = !!d.isVip
    if (Array.isArray(d.genreNameList) && d.genreNameList.length > 0) {
      genreNames.value = d.genreNameList.filter((g: any) => g)
    }
    if (d.images) {
      try {
        const imgs = typeof d.images === 'string' ? JSON.parse(d.images) : d.images
        if (Array.isArray(imgs)) galleryImages.value = imgs.filter(Boolean)
      } catch { /* ignore */ }
    }
    if (d.trailerUrl) trailerUrl.value = d.trailerUrl
    if (d.trailers) {
      try {
        const tl = typeof d.trailers === 'string' ? JSON.parse(d.trailers) : d.trailers
        if (Array.isArray(tl)) trailers.value = tl.filter((t: any) => t?.url)
      } catch { /* ignore */ }
    }
    if (d.fileType) fileType.value = d.fileType
    if (d.fileSize) fileSize.value = d.fileSize
    if (d.ratingScore != null) ratingScore.value = Number(d.ratingScore) || 0
    if (d.ratingCount != null) ratingCount.value = Number(d.ratingCount) || 0
  }
  loadSimilar()
}

/**
 * 拉取影片详情元数据。
 *
 * 优先按 movieMd5 查询——它是路由自带的稳定参数；查询失败再回退 movieId。
 * 这样即使来源页没有用 ?id= 透传 movieId（典型场景：从播放页点"返回"），
 * 详情页依然能拿到简介 / 影片类型 / 海报集 / 评分，不会出现"页面缺内容且无报错"。
 */
async function fetchDetailData(): Promise<any | null> {
  if (movieMd5.value) {
    try {
      const res = await getMovieDetailByMd5(movieMd5.value)
      if (res?.code === 200 && res?.data) return res.data
    } catch (e) { /* 落到下方 movieId 兜底 */ }
  }
  if (movieId.value) {
    try {
      const res = await getMovieDetail(movieId.value)
      if (res?.code === 200 && res?.data) return res.data
    } catch (e) { /* 忽略：详情缺失不应影响页面其余部分渲染 */ }
  }
  return null
}

onMounted(async () => {
  try {
    const d = await fetchDetailData()
    if (d) {
      description.value = d.description || d.movieDescription || ''
      if (!name.value && d.movieName) name.value = d.movieName
      if (!poster.value && d.mainPoster) poster.value = d.mainPoster
      if (d.isVip != null) isVip.value = !!d.isVip

      // 影片类型（genreNameList）
      if (Array.isArray(d.genreNameList) && d.genreNameList.length > 0) {
        genreNames.value = d.genreNameList.filter((g: any) => g)
      }

      // 解析图集
      if (d.images) {
        try {
          const imgs = typeof d.images === 'string' ? JSON.parse(d.images) : d.images
          if (Array.isArray(imgs)) galleryImages.value = imgs.filter(Boolean)
        } catch { /* ignore */ }
      }

      // 预告片
      if (d.trailerUrl) trailerUrl.value = d.trailerUrl
      if (d.trailers) {
        try {
          const tl = typeof d.trailers === 'string' ? JSON.parse(d.trailers) : d.trailers
          if (Array.isArray(tl)) trailers.value = tl.filter((t: any) => t?.url)
        } catch { /* ignore */ }
      }

      // 文件信息
      if (d.fileType) fileType.value = d.fileType
      if (d.fileSize) fileSize.value = d.fileSize
      // 评分（后端无评分时为 0）
      if (d.ratingScore != null) ratingScore.value = Number(d.ratingScore) || 0
      if (d.ratingCount != null) ratingCount.value = Number(d.ratingCount) || 0

      // 弹幕导入要关联的内容ID
      if (d.contentId != null) detailContentId.value = Number(d.contentId)
    }
  } catch (e) { /* 简介等非必须信息，失败不影响页面渲染 */ }

  // 加载音轨/字幕/分辨率信息
  loadPlaybackOptions()

  // 弹幕数（"导入弹幕"按钮上的角标）
  loadDanmakuCount()

  // 相关推荐
  loadSimilar()
  // 加载演职员
  loadCast()
  // 查询收藏状态
  checkFavorite()
})

async function loadPlaybackOptions() {
  if (!movieMd5.value) return
  try {
    const token = localStorage.getItem('weiziUserToken') || ''
    const resp = await fetch(`${API_BASE}/user/media/playback/options?movieMd5=${movieMd5.value}`, {
      headers: { 'Weizi-User-Authorization': token }
    })
    if (!resp.ok) return
    const data = await resp.json()
    const opt = data.data || {}
    if (opt.maxSourceResolution) maxResolution.value = opt.maxSourceResolution
    if (Array.isArray(opt.audioTracks) && opt.audioTracks.length > 0) {
      audioTracks.value = opt.audioTracks.map((a: any) => ({
        title: a.title,
        language: a.language,
        srclang: a.srclang,
        channels: a.channels
      }))
    }
    if (Array.isArray(opt.subtitleTracks) && opt.subtitleTracks.length > 0) {
      subtitleTracks.value = opt.subtitleTracks.map((s: any) => ({
        title: s.title,
        language: s.language,
        srclang: s.srclang,
        isExternal: !!s.isExternal
      }))
    }
  } catch (e) { /* 非必须 */ }
}
</script>

<style scoped lang="scss">
.detail-page {
  padding: 20px 24px 40px;
  min-height: 100%;
  box-sizing: border-box;
  max-width: 1100px;
  margin: 0 auto;
}

/* ====== 相关推荐 ====== */
.similar-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 16px 12px;
}
.similar-card {
  cursor: pointer;
}
.similar-poster-wrap {
  position: relative;
  aspect-ratio: 2 / 3;
  border-radius: var(--wz-radius);
  overflow: hidden;
  background: var(--wz-bg-placeholder);
  transition: transform var(--wz-duration) var(--wz-ease);
}
.similar-card:hover .similar-poster-wrap {
  transform: translateY(-4px);
  box-shadow: var(--wz-shadow-lg);
}
.similar-poster {
  width: 100%;
  height: 100%;
  display: block;
}
.similar-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--wz-bg-placeholder);
  color: var(--wz-text-placeholder);
  font-size: var(--wz-font-sm);
}
.similar-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
  opacity: 0;
  transition: opacity var(--wz-duration) var(--wz-ease);
}
.similar-card:hover .similar-mask {
  opacity: 1;
}
.similar-play {
  width: 42px;
  height: 42px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.92);
  color: #111;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
}
.similar-name {
  margin-top: 8px;
  font-size: var(--wz-font-sm);
  color: var(--wz-text-primary);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ====== 移动端适配 ======
   详情页是家人看得最多的页（点海报就进来）。小屏下 240px 宽的海报
   会把右侧信息挤得没法读，因此改为上下堆叠 + 缩小海报。 */
@media (max-width: 768px) {
  .detail-page {
    padding: 12px 12px 32px;
  }
  .detail-hero {
    flex-direction: column;
    align-items: center;
    gap: 16px;
    padding: 16px;
    margin-bottom: 14px;
  }
  .hero-poster {
    align-self: center;
  }
  .poster-img {
    width: 150px;
    height: 214px;
  }
  .hero-info {
    width: 100%;
  }
  .detail-hero :deep(.el-button) {
    width: 100%;
  }
  /* 小屏一排放 3 张推荐，避免卡片过大导致一屏看不到几部 */
  .similar-grid {
    grid-template-columns: repeat(auto-fill, minmax(96px, 1fr));
    gap: 12px 8px;
  }
}

/* ====== Hero 主信息区 ====== */
.detail-hero {
  display: flex;
  gap: 28px;
  background: linear-gradient(135deg, #1c1c2e 0%, #16162a 100%);
  border-radius: 14px;
  padding: 28px;
  margin-bottom: 20px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.35);
}
.hero-poster {
  position: relative;
  flex: none;
}
.poster-img {
  width: 240px;
  height: 340px;
  border-radius: 10px;
  object-fit: cover;
  background: #333;
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.45);
}
.resolution-badge {
  position: absolute;
  bottom: 8px;
  left: 8px;
  padding: 2px 8px;
  background: rgba(251, 114, 153, 0.9);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  border-radius: 4px;
}
.hero-info {
  flex: 1;
  color: #fff;
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.title {
  font-size: 26px;
  margin: 0;
  line-height: 1.3;
}
.genre-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 10px;
}
.genre-tag {
  padding: 3px 12px;
  background: rgba(64, 158, 255, 0.12);
  border: 1px solid rgba(64, 158, 255, 0.35);
  color: #79b8ff;
  border-radius: 14px;
  font-size: 12px;
  font-weight: 500;
}
.vip-badge {
  background: linear-gradient(135deg, #ff650f, #ff8f35);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 4px;
}
.free-badge {
  background: linear-gradient(135deg, #2a7d4f, #3da76a);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  padding: 3px 10px;
  border-radius: 4px;
}
.desc {
  margin-top: 16px;
  line-height: 1.75;
  color: rgba(255, 255, 255, 0.72);
  white-space: pre-wrap;
  font-size: 14px;
  max-height: 140px;
  overflow-y: auto;
  &::-webkit-scrollbar { width: 4px; }
  &::-webkit-scrollbar-thumb { background: rgba(255,255,255,0.2); border-radius: 2px; }
}
.rating-row {
  margin-top: 14px;
}

.meta-row {
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
  margin-top: 16px;
}
.meta-tag {
  padding: 3px 10px;
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 12px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.65);
}
.actions {
  margin-top: auto;
  padding-top: 18px;
}
/* "导入弹幕"按钮上的弹幕数角标 */
.dm-count {
  margin-left: 4px;
  padding: 0 6px;
  border-radius: 9px;
  background: var(--wz-brand, #0098ff);
  color: #fff;
  font-size: 11px;
  line-height: 17px;
}
.tip {
  margin-top: 10px;
  font-size: 13px;
  color: #ffb74d;
}
.tip.ok {
  color: #81c784;
}

/* ====== 通用 Section ====== */
.detail-section {
  background: #1a1a2e;
  border-radius: 12px;
  padding: 20px 22px;
  margin-bottom: 16px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.25);
}
.section-title {
  font-size: 17px;
  color: #fff;
  margin: 0 0 14px 0;
  display: flex;
  align-items: center;
  gap: 6px;
}

/* ====== 图集 ====== */
.gallery-scroll {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding-bottom: 6px;
  &::-webkit-scrollbar { height: 5px; }
  &::-webkit-scrollbar-thumb { background: rgba(255,255,255,0.15); border-radius: 3px; }
}
.gallery-item {
  flex: none;
  width: 200px;
  height: 120px;
  border-radius: 8px;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.2s, box-shadow 0.2s;
  &:hover {
    transform: translateY(-3px);
    box-shadow: 0 6px 18px rgba(0, 0, 0, 0.45);
  }
  :deep(.el-image) {
    width: 100%;
    height: 100%;
  }
}
.gallery-placeholder {
  width: 100%;
  height: 100%;
  background: #252540;
}

/* ====== 预告片 ====== */
.trailer-main {
  margin-bottom: 12px;
}
.trailer-video {
  width: 100%;
  max-height: 400px;
  border-radius: 8px;
  background: #000;
}
.trailer-list {
  display: flex;
  gap: 12px;
  overflow-x: auto;
  &::-webkit-scrollbar { height: 5px; }
  &::-webkit-scrollbar-thumb { background: rgba(255,255,255,0.15); border-radius: 3px; }
}
.trailer-item {
  flex: none;
  width: 180px;
  cursor: pointer;
  .trailer-thumb {
    position: relative;
    width: 180px;
    height: 100px;
    border-radius: 8px;
    overflow: hidden;
    :deep(.el-image) { width: 100%; height: 100%; }
  }
  .play-overlay {
    position: absolute;
    inset: 0;
    display: flex;
    align-items: center;
    justify-content: center;
    background: rgba(0, 0, 0, 0.35);
    color: #fff;
    transition: background 0.2s;
  }
  &:hover .play-overlay { background: rgba(251, 114, 153, 0.55); }
  .trailer-name {
    display: block;
    margin-top: 6px;
    font-size: 12px;
    color: rgba(255, 255, 255, 0.75);
    text-align: center;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }
}
.thumb-placeholder {
  width: 100%;
  height: 100%;
  background: #252540;
}

/* ====== 演职员 ====== */
.crew-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 18px;
  margin-bottom: 16px;
}
.crew-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
}
.crew-role {
  color: #fb7299;
  font-weight: 600;
}
.crew-name {
  color: rgba(255, 255, 255, 0.85);
  cursor: pointer;
  transition: color 0.2s;
  &:hover {
    color: #fb7299;
  }
}
.cast-scroll {
  display: flex;
  gap: 14px;
  overflow-x: auto;
  padding-bottom: 6px;
  &::-webkit-scrollbar {
    height: 5px;
  }
  &::-webkit-scrollbar-thumb {
    background: rgba(255, 255, 255, 0.15);
    border-radius: 3px;
  }
}
.cast-card {
  flex: none;
  width: 84px;
  cursor: pointer;
  text-align: center;
  transition: transform 0.2s;
  &:hover {
    transform: translateY(-3px);
  }
}
.cast-avatar {
  width: 72px;
  height: 72px;
  margin: 0 auto;
  border-radius: 50%;
  overflow: hidden;
  background: #252540;
  :deep(.el-image) {
    width: 100%;
    height: 100%;
  }
}
.cast-avatar-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #2a2a40, #3a3a55);
  color: #fff;
  font-size: 24px;
  font-weight: 700;
}
.cast-name {
  margin-top: 7px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.85);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.cast-character {
  margin-top: 2px;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.45);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ====== 音轨 / 字幕 ====== */
.track-block {
  &:not(:last-child) { margin-bottom: 16px; }
}
.track-subtitle {
  font-size: 14px;
  color: rgba(255, 255, 255, 0.85);
  margin: 0 0 10px 0;
}
.track-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.track-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  background: rgba(255, 255, 255, 0.06);
  border: 1px solid rgba(255, 255, 255, 0.1);
  border-radius: 16px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.78);
}
.chip-lang {
  font-weight: 700;
  color: #fb7299;
  text-transform: uppercase;
  font-size: 11px;
}
.chip-name {
  max-width: 140px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.chip-extra {
  font-size: 10px;
  padding: 1px 6px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.08);
  color: rgba(255, 255, 255, 0.55);
}
.tag-external { background: rgba(33, 150, 243, 0.15); color: #64b5f6 !important; }
.tag-embedded { background: rgba(156, 39, 176, 0.15); color: #ce93d8 !important; }

/* ====== 弹窗 ====== */
.dialog-error {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #252540;
  color: rgba(255,255,255,0.4);
}
</style>
