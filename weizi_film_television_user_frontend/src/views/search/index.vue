<template>
  <div class="search-page">
    <header class="search-header">
      <h1 class="search-title">
        <template v-if="keyword">“{{ keyword }}” 的搜索结果</template>
        <template v-else>全部影片</template>
      </h1>
      <span v-if="!loading" class="search-count">共 {{ total }} 部</span>
    </header>

    <!-- 搜索结果网格 -->
    <div v-if="list.length" class="movie-grid">
      <div
        v-for="item in list"
        :key="item.movieMd5"
        class="movie-card"
        @click="goDetail(item)"
      >
        <div class="poster-wrap">
          <el-image :src="item.mainPoster" fit="cover" class="poster" lazy>
            <template #error>
              <div class="poster-fallback">暂无海报</div>
            </template>
          </el-image>

          <span v-if="item.isVip" class="corner-vip">VIP</span>
          <span v-if="hasRating(item)" class="corner-score">
            {{ formatScore(item.ratingScore) }}
          </span>

          <div class="hover-mask">
            <span class="play-circle">▶</span>
          </div>
          <div class="bottom-mask"></div>
        </div>
        <div class="card-title" :title="item.movieName">{{ item.movieName }}</div>
      </div>
    </div>

    <!-- 搜索历史：家里人常搜那几部片，留个快捷入口比每次重新打字方便。
         仅在「尚未输入关键词时」展示，避免干扰当前搜索结果。 -->
    <div v-if="!keyword && searchHistory.length" class="history-bar">
      <div class="history-label">
        <span>最近搜索</span>
        <el-button link type="info" @click="clearHistory">清空</el-button>
      </div>
      <div class="history-tags">
        <el-tag
          v-for="h in searchHistory"
          :key="h"
          class="history-tag"
          round
          effect="plain"
          closable
          @click="applyHistory(h)"
          @close="removeHistory(h)"
        >
          {{ h }}
        </el-tag>
      </div>
    </div>

    <!-- 空态：区分「没搜到」和「库里还没片」，给用户不同的下一步引导 -->
    <el-empty v-else-if="!loading" :description="emptyText">
      <el-button v-if="keyword" type="primary" plain @click="clearKeyword">
        清空关键词
      </el-button>
      <el-button v-else type="primary" @click="router.push('/channel/choice')">
        去首页看看
      </el-button>
    </el-empty>

    <!-- 分页：搜索结果用明确分页，而不是无限滚动，方便家人翻找 -->
    <div v-if="total > pageSize" class="pager">
      <el-pagination
        v-model:current-page="pageNum"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        @current-change="handlePageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, watch, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { searchMovies } from '@/api/movie'

/* ---------------- 搜索历史 ----------------
   纯本地记录，不涉及后端：这是个人浏览习惯，没必要存到服务器上。 */
const HISTORY_KEY = 'weizi-search-history'
const HISTORY_MAX = 10

const searchHistory = ref<string[]>([])

function loadHistory() {
  try {
    const raw = localStorage.getItem(HISTORY_KEY)
    const arr = raw ? JSON.parse(raw) : []
    if (Array.isArray(arr)) {
      searchHistory.value = arr.filter((x: any) => typeof x === 'string' && x.trim())
    }
  } catch {
    searchHistory.value = []
  }
}

function saveHistory(list: string[]) {
  try {
    localStorage.setItem(HISTORY_KEY, JSON.stringify(list))
  } catch { /* 隐私模式下可能不可写，忽略即可 */ }
}

/** 记录一次搜索：去重后置顶，并限制条数，避免越积越多 */
function pushHistory(kw: string) {
  const v = kw.trim()
  if (!v) return
  const next = [v, ...searchHistory.value.filter(x => x !== v)].slice(0, HISTORY_MAX)
  searchHistory.value = next
  saveHistory(next)
}

function removeHistory(kw: string) {
  const next = searchHistory.value.filter(x => x !== kw)
  searchHistory.value = next
  saveHistory(next)
}

function clearHistory() {
  searchHistory.value = []
  saveHistory([])
}

function applyHistory(kw: string) {
  router.push({ name: 'Search', query: { keyword: kw } })
}

const route = useRoute()
const router = useRouter()

const list = ref<any[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 30
const loading = ref(false)

const keyword = computed(() => ((route.query.keyword as string) || '').trim())

const emptyText = computed(() => {
  if (keyword.value) return `没有找到与“${keyword.value}”相关的影片，换个关键词试试`
  return '片库里还没有影片'
})

function hasRating(item: any) {
  return Number(item?.ratingScore) > 0
}
function formatScore(score: any) {
  return Number(score || 0).toFixed(1)
}

async function load() {
  loading.value = true
  try {
    const res: any = await searchMovies(keyword.value, pageNum.value, pageSize)
    if (res?.code === 200 && res?.data) {
      // 后端返回 WeiZiPageResult：{ records, total }；这里兼容 list 字段
      const data = res.data
      list.value = data.records || data.list || []
      total.value = Number(data.total || 0)
      // 只记录真正有结果的搜索，避免把打错的词也留在历史里
      if (keyword.value && list.value.length > 0) {
        pushHistory(keyword.value)
      }
    } else {
      list.value = []
      total.value = 0
    }
  } catch (e) {
    list.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function goDetail(item: any) {
  router.push({
    path: `/detail/${item.movieMd5}`,
    query: {
      name: item.movieName,
      poster: item.mainPoster,
      vip: String(!!item.isVip),
      id: item.movieId
    }
  })
}

function handlePageChange() {
  load()
  // 回到结果顶部，避免翻页后停在页面中段不知道发生了什么
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function clearKeyword() {
  router.replace({ name: 'Search' })
}

// 关键词变化时回到第一页，否则会出现"第3页但只有1条结果"的困惑
watch(keyword, () => {
  pageNum.value = 1
  load()
})

onMounted(() => {
  loadHistory()
  load()
})
</script>

<style lang="scss" scoped>
.search-page {
  padding: 8px 0 40px;
}
.search-header {
  display: flex;
  align-items: baseline;
  gap: 12px;
  margin-bottom: 20px;
}
.search-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--wz-text-primary);
}
.search-count {
  font-size: 13px;
  color: var(--wz-text-placeholder);
}

.history-bar {
  margin-bottom: 18px;
}
.history-label {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--wz-text-placeholder);
  margin-bottom: 8px;
}
.history-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.history-tag {
  cursor: pointer;
}

.movie-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 20px 16px;
}

.movie-card {
  cursor: pointer;
}
.poster-wrap {
  position: relative;
  aspect-ratio: 2 / 3;
  border-radius: var(--wz-radius);
  overflow: hidden;
  background: var(--wz-bg-placeholder);
  transition: transform var(--wz-duration) var(--wz-ease),
    box-shadow var(--wz-duration) var(--wz-ease);
}
.movie-card:hover .poster-wrap {
  transform: translateY(-4px);
  box-shadow: var(--wz-shadow-lg);
}
.poster {
  width: 100%;
  height: 100%;
  display: block;
}
.poster-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--wz-bg-placeholder);
  color: var(--wz-text-placeholder);
  font-size: var(--wz-font-sm);
}
.corner-vip,
.corner-score {
  position: absolute;
  top: 8px;
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
  z-index: 2;
}
.corner-vip {
  left: 8px;
  background: linear-gradient(135deg, #ff9800, #ff5722);
}
.corner-score {
  right: 8px;
  background: rgba(0, 0, 0, 0.65);
}
.hover-mask {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
  opacity: 0;
  transition: opacity var(--wz-duration) var(--wz-ease);
  z-index: 1;
}
.movie-card:hover .hover-mask {
  opacity: 1;
}
.play-circle {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.9);
  color: #111;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
}
.bottom-mask {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 40%;
  background: linear-gradient(to top, rgba(0, 0, 0, 0.55), transparent);
  pointer-events: none;
}
.card-title {
  margin-top: 8px;
  font-size: var(--wz-font-sm);
  color: var(--wz-text-primary);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.pager {
  margin-top: 28px;
  display: flex;
  justify-content: center;
}

/* 移动端：缩小间距，一排放 3 张更合适 */
@media (max-width: 768px) {
  .movie-grid {
    grid-template-columns: repeat(auto-fill, minmax(104px, 1fr));
    gap: 14px 10px;
  }
  .search-title {
    font-size: 17px;
  }
}
</style>
