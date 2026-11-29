<template>
  <div class="home-page">
    <!-- ==================== Hero Banner（取前 5 部影片轮播）==================== -->
    <section v-if="banners.length" class="hero-section">
      <el-carousel
        ref="carouselRef"
        class="hero-carousel"
        indicator-position="none"
        arrow="never"
        :autoplay="isAutoplay"
        :interval="5000"
        height="100%"
        @change="handleChangeCarousel"
      >
        <el-carousel-item v-for="item in banners" :key="item.movieMd5">
          <div class="hero-item">
            <!-- 背景：主海报放大模糊，营造影院氛围 -->
            <div
              class="hero-bg"
              :style="{ backgroundImage: `url(${item.mainPoster})` }"
            ></div>
            <div class="hero-mask"></div>

            <div class="hero-content">
              <div class="hero-poster">
                <el-image :src="item.mainPoster" fit="cover" class="poster-img">
                  <template #error>
                    <div class="poster-fallback">暂无海报</div>
                  </template>
                </el-image>
              </div>

              <div class="hero-info">
                <div class="hero-title-row">
                  <h1 class="hero-title">{{ item.movieName }}</h1>
                  <span v-if="item.isVip" class="vip-badge">VIP</span>
                  <span v-else class="free-badge">免费</span>
                </div>
                <div class="hero-actions">
                  <button class="btn-primary" @click="goPlay(item)">
                    <span class="play-icon">▶</span> 立即播放
                  </button>
                  <button class="btn-ghost" @click="goDetail(item)">查看详情</button>
                </div>
              </div>
            </div>
          </div>
        </el-carousel-item>
      </el-carousel>

      <!-- 自定义指示器（缩略图） -->
      <div class="hero-indicators">
        <div
          v-for="(item, index) in banners"
          :key="`ind_${item.movieMd5}`"
          class="indicator"
          :class="{ active: carouselIndex === index }"
          @mouseenter="switchBanner(index)"
          @click="switchBanner(index)"
        >
          <span class="indicator-bar"></span>
        </div>
      </div>
    </section>

    <!-- ==================== 继续观看 ====================
         只在登录后且有未看完的影片时出现。家庭场景里"接着上次看"是高频入口，
         放在列表之前比塞在个人中心里实用得多。 -->
    <section v-if="continueList.length" class="continue-section">
      <div class="continue-inner">
        <h2 class="section-title">继续观看</h2>
        <div class="continue-row">
          <div
            v-for="item in continueList"
            :key="item.movieMd5"
            class="continue-card"
            @click="goPlay(item)"
          >
            <div class="continue-poster-wrap">
              <el-image :src="item.mainPoster" fit="cover" class="continue-poster" lazy>
                <template #error>
                  <div class="poster-fallback">暂无海报</div>
                </template>
              </el-image>
              <!-- 播放按钮浮层：明确这是"继续播"而不是"看详情" -->
              <div class="continue-mask">
                <span class="play-circle">▶</span>
              </div>
              <!-- 进度条：显示看到哪儿了 -->
              <div class="progress-track">
                <div class="progress-fill" :style="{ width: (item.percent || 0) + '%' }"></div>
              </div>
            </div>
            <div class="continue-name" :title="item.movieName">{{ item.movieName }}</div>
            <div class="continue-progress-text">已看 {{ item.percent || 0 }}%</div>
          </div>
        </div>
      </div>
    </section>

    <!-- ==================== 影片列表 ==================== -->
    <section class="content-section">
      <!-- 分类导航 -->
      <div class="filter-bar">
        <h2 class="section-title">重磅热播</h2>
        <div class="tag-list">
          <button
            class="tag-btn"
            :class="{ active: selected === null }"
            @click="changeChannel(null)"
          >
            全部
          </button>
          <button
            v-for="(tag, index) in hotTags"
            :key="tag.channelId"
            class="tag-btn"
            :class="{ active: selected === index }"
            @click="changeChannel(index)"
          >
            {{ tag.channelName }}
          </button>
        </div>
      </div>

      <!-- 类型 + 排序筛选：片库变大后，"找片"比"看片"更花时间 -->
      <div class="filter-bar filter-bar--sub">
        <div class="tag-list">
          <button
            class="tag-btn tag-btn--sm"
            :class="{ active: selectedGenre === null }"
            @click="changeGenre(null)"
          >全部类型</button>
          <button
            v-for="g in genres"
            :key="g.genreId"
            class="tag-btn tag-btn--sm"
            :class="{ active: selectedGenre === g.genreId }"
            @click="changeGenre(g.genreId)"
          >{{ g.genreName }}</button>
        </div>

        <div class="sort-group">
          <button
            v-for="o in ORDER_OPTIONS"
            :key="o.value"
            class="tag-btn tag-btn--sm"
            :class="{ active: queryForm.orderBy === o.value }"
            @click="changeOrder(o.value)"
          >{{ o.label }}</button>
        </div>
      </div>

      <!-- 海报网格 -->
      <div v-if="resultData.length" class="movie-grid">
        <div
          v-for="item in resultData"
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

            <!-- VIP 角标 -->
            <span v-if="item.isVip" class="corner-vip">VIP</span>

            <!-- 评分角标：无评分时（0）不展示，避免"0.0分"误导用户 -->
            <span v-if="hasRating(item)" class="corner-score">
              {{ formatScore(item.ratingScore) }}
            </span>

            <!-- 悬浮播放遮罩 -->
            <div class="hover-mask">
              <span class="play-circle">▶</span>
            </div>

            <!-- 底部标题渐变 -->
            <div class="bottom-mask"></div>
          </div>
          <div class="card-title" :title="item.movieName">{{ item.movieName }}</div>
        </div>
      </div>

      <el-empty v-else-if="!isLoading" description="暂无影片" />

      <!-- 加载中 / 加载完毕 -->
      <div
        v-if="isLoading"
        v-loading="isLoading"
        :element-loading-spinner="loadingSVG"
        element-loading-background="rgba(15, 15, 26, 0.6)"
        class="loading-block"
      ></div>
      <div v-else-if="isFinish" class="finish-tip">已经到底啦 ~</div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from "vue";
import { useRouter } from "vue-router";
import { getHotTags, getMovieChannelList } from "@/api/channel/index.ts";
import { WeiZiResult } from "@/utils/result/WeiZiResult.ts";
import { useScrollAndLoadStore } from "@/stores/scrollAndLoadStroe.ts";
import { storeToRefs } from "pinia";
import { getContinueWatching } from "@/api/interaction";
import { getMovieGenres } from "@/api/movie";
import { useUserStore } from "@/stores/user";

const scrollAndLoadStore = useScrollAndLoadStore();
const {
  isLoading,
  params,
  resultData,
  customMethod,
  isFinish
} = storeToRefs(scrollAndLoadStore);

const router = useRouter();
const userStore = useUserStore();
const carouselRef = ref();
const isAutoplay = ref(true);
const carouselIndex = ref(0);
const hotTags = ref<any[]>([]);
const selected = ref<number | null>(null);

/** "继续观看"：最近观看但未看完的影片 */
const continueList = ref<any[]>([]);

/** 影片类型（后端只返回"确实有片"的类型，避免出现点了没结果的选项） */
const genres = ref<any[]>([]);
async function loadGenres() {
  try {
    const res: any = await getMovieGenres();
    const data = res?.data;
    if (data?.code === 200 && Array.isArray(data.data)) {
      genres.value = data.data;
    }
  } catch {
    genres.value = [];
  }
}

async function loadContinueWatching() {
  // 未登录时后端返回空列表，但这里先判断可以省掉一次无谓请求
  if (!userStore.isLogin) {
    continueList.value = [];
    return;
  }
  try {
    const res: any = await getContinueWatching(12);
    // 注意两层结构：axios 的 res.data 才是后端响应体
    const data = res?.data;
    if (data?.code === 200 && Array.isArray(data.data)) {
      continueList.value = data.data;
    } else {
      continueList.value = [];
    }
  } catch {
    // 首页的续播是锦上添花，失败不能影响主体内容渲染
    continueList.value = [];
  }
}

/** Banner 取列表前 5 部，避免轮播过长 */
const banners = computed(() => (resultData.value || []).slice(0, 5));

const queryForm = ref({
  pageNum: 1,
  pageSize: 30,
  channelId: null as number | null,
  // 类型筛选与排序：null / 'latest' 表示不额外过滤
  genreId: null as number | null,
  orderBy: "latest" as string
});

const loadingSVG = `<svg viewBox="0 0 1024 1024" xmlns="http://www.w3.org/2000/svg" width="50" height="50"><path d="M876.864 782.592c3.264 0 6.272-3.2 6.272-6.656 0-3.456-3.008-6.592-6.272-6.592-3.264 0-6.272 3.2-6.272 6.592 0 3.456 3.008 6.656 6.272 6.656zM512 1018.24c3.456 3.648 8.32 5.76 13.184 5.76a18.368 18.368 0 0 0 13.184-5.76 20.608 20.608 0 0 0 0-27.968 18.368 18.368 0 0 0-13.184-5.824 18.368 18.368 0 0 0-13.184 5.76 20.608 20.608 0 0 0 0 28.032zM12.736 564.672a42.88 42.88 0 0 0 30.784 13.44 42.88 42.88 0 0 0 30.784-13.44 48.128 48.128 0 0 0 0-65.216 42.88 42.88 0 0 0-30.72-13.44 42.88 42.88 0 0 0-30.848 13.44 48.128 48.128 0 0 0 0 65.216z" fill="#fb7299"/></svg>`;

/** 评分展示：后端无评分时 score=0 且 count=0，此时不显示角标 */
function hasRating(item: any) {
  const count = Number(item?.ratingCount) || 0;
  const score = Number(item?.ratingScore) || 0;
  return count > 0 && score > 0;
}

function formatScore(score: any) {
  const n = Number(score) || 0;
  return n.toFixed(1);
}

function goDetail(item: any) {
  router.push({
    path: `/detail/${item.movieMd5}`,
    query: {
      name: item.movieName,
      poster: item.mainPoster,
      vip: String(item.isVip),
      id: item.movieId
    }
  });
}

function goPlay(item: any) {
  router.push({
    path: `/play/${item.movieMd5}`,
    query: {
      name: item.movieName,
      poster: item.mainPoster,
      vip: String(item.isVip),
      // 带上 movieId，播放页"返回详情"时可原样传回，省一次反查
      id: item.movieId
    }
  });
}

/** 切换频道：重置分页与列表后重新拉取 */
function changeChannel(index: number | null) {
  selected.value = index;
  queryForm.value.pageNum = 1;
  // index 为 0 时不能走 falsy 判断，需显式判断 0
  queryForm.value.channelId =
    index !== null && index !== undefined
      ? (hotTags.value[index]?.channelId ?? null)
      : null;
  scrollAndLoadStore.resetIsLoading();
  scrollAndLoadStore.resetIsFinish();
  scrollAndLoadStore.resetResultData();
  scrollAndLoadStore.setParams(queryForm.value);
}

/** 类型筛选：null 表示不限 */
const selectedGenre = ref<number | null>(null);
function changeGenre(genreId: number | null) {
  selectedGenre.value = genreId;
  queryForm.value.genreId = genreId;
  reloadList();
}

/** 排序方式（与后端白名单一致） */
const ORDER_OPTIONS = [
  { label: "最近更新", value: "latest" },
  { label: "评分最高", value: "rating" },
  { label: "最早添加", value: "oldest" }
];

function changeOrder(order: string) {
  queryForm.value.orderBy = order;
  reloadList();
}

/** 筛选条件变化后的统一重载（重置分页，避免停在不存在的页码上） */
function reloadList() {
  queryForm.value.pageNum = 1;
  scrollAndLoadStore.resetIsLoading();
  scrollAndLoadStore.resetIsFinish();
  scrollAndLoadStore.resetResultData();
  scrollAndLoadStore.setParams(queryForm.value);
}

function handleChangeCarousel(index: number) {
  carouselIndex.value = index;
}

/** 指示器切换轮播；鼠标移入时暂停自动播放，移出恢复 */
function switchBanner(index: number) {
  carouselRef.value?.setActiveItem?.(index);
  carouselIndex.value = index;
}

onMounted(async () => {
  scrollAndLoadStore.setParams(queryForm.value);
  scrollAndLoadStore.setCustomMethod(getMovieChannelList);
  getHotTags().then((res: WeiZiResult) => {
    hotTags.value = (res as any)?.data?.data || [];
  });
  loadGenres();

  // 先确保登录态已恢复（刷新页面时 token 在 localStorage，但 store 需要重建），
  // 否则"继续观看"会因为 isLogin 还是 false 而直接跳过不加载
  await userStore.restore();
  loadContinueWatching();
  scrollAndLoadStore.setIsLoading(true);
  customMethod
    .value?.(params.value)
    ?.then((res: WeiZiResult) => {
      const payload: any = (res as any)?.data;
      if (payload?.code === 200 && payload?.data) {
        scrollAndLoadStore.setResultData(payload.data);
        const nextPageNum = (params.value.pageNum || 0) + 1;
        scrollAndLoadStore.setParams({ ...params.value, pageNum: nextPageNum });
      } else if (!payload?.data || payload.data.length < 10) {
        scrollAndLoadStore.setIsFinish(true);
      }
    })
    .finally(() => {
      scrollAndLoadStore.setIsLoading(false);
      scrollAndLoadStore.setIsHasCustomMethod(true);
    });
});

onUnmounted(() => {
  scrollAndLoadStore.resetResultData();
});
</script>

<style scoped lang="scss">
.home-page {
  min-height: 100%;
  background: var(--wz-bg-page);
}

/* ==================== Hero Banner ==================== */
.hero-section {
  position: relative;
  height: 420px;
  overflow: hidden;
}
.hero-carousel {
  height: 100%;
}
.hero-item {
  position: relative;
  height: 100%;
  display: flex;
  align-items: center;
}
.hero-bg {
  position: absolute;
  inset: 0;
  background-size: cover;
  background-position: center 20%;
  filter: blur(28px) brightness(0.55);
  transform: scale(1.2);
}
.hero-mask {
  position: absolute;
  inset: 0;
  background: linear-gradient(
    90deg,
    rgba(15, 15, 26, 0.95) 0%,
    rgba(15, 15, 26, 0.7) 45%,
    rgba(15, 15, 26, 0.3) 100%
  );
}
.hero-content {
  position: relative;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 28px;
  max-width: var(--wz-max-width);
  margin: 0 auto;
  padding: 0 var(--wz-space-xl);
  width: 100%;
}
.hero-poster {
  flex: none;
}
.poster-img {
  width: 168px;
  height: 240px;
  border-radius: var(--wz-radius);
  background: var(--wz-bg-placeholder);
  box-shadow: var(--wz-shadow-lg);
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
.hero-info {
  min-width: 0;
}
.hero-title-row {
  display: flex;
  align-items: center;
  gap: var(--wz-space-sm);
  flex-wrap: wrap;
}
.hero-title {
  font-size: 30px;
  font-weight: 700;
  color: #fff;
  margin: 0;
  text-shadow: 0 2px 12px rgba(0, 0, 0, 0.6);
}
.vip-badge,
.free-badge {
  padding: 2px 9px;
  border-radius: var(--wz-radius-sm);
  font-size: var(--wz-font-sm);
  font-weight: 600;
  color: #fff;
}
.vip-badge {
  background: var(--wz-vip-gradient);
}
.free-badge {
  background: linear-gradient(135deg, #2a7d4f, #3da76a);
}
.hero-actions {
  display: flex;
  gap: var(--wz-space);
  margin-top: var(--wz-space-md);
}
.btn-primary,
.btn-ghost {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 9px 22px;
  border-radius: var(--wz-radius-full);
  font-size: var(--wz-font-md);
  font-weight: 600;
  cursor: pointer;
  border: 1px solid transparent;
  transition: all var(--wz-duration) var(--wz-ease);
}
.btn-primary {
  background: var(--wz-brand);
  color: #fff;
  box-shadow: var(--wz-shadow-brand);
  &:hover {
    background: var(--wz-brand-hover);
    transform: translateY(-2px);
  }
}
.btn-ghost {
  background: rgba(255, 255, 255, 0.1);
  border-color: var(--wz-border-strong);
  color: #fff;
  &:hover {
    background: rgba(255, 255, 255, 0.18);
  }
}
.play-icon {
  font-size: var(--wz-font-sm);
}

/* 自定义指示器 */
.hero-indicators {
  position: absolute;
  bottom: 18px;
  left: 50%;
  transform: translateX(-50%);
  display: flex;
  gap: var(--wz-space-sm);
  z-index: 10;
}
.indicator {
  cursor: pointer;
  padding: 6px 0;
}
.indicator-bar {
  display: block;
  width: 26px;
  height: 3px;
  border-radius: 2px;
  background: rgba(255, 255, 255, 0.3);
  transition: all var(--wz-duration) var(--wz-ease);
}
.indicator.active .indicator-bar,
.indicator:hover .indicator-bar {
  background: var(--wz-brand);
  width: 34px;
}

/* 类型 / 排序筛选栏：与频道栏拉开层级，用小号按钮区分 */
.filter-bar--sub {
  margin-top: 10px;
  padding-top: 10px;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.06);
}
.tag-btn--sm {
  padding: 5px 12px;
  font-size: 13px;
}
.sort-group {
  display: flex;
  gap: 8px;
  flex: 0 0 auto;
}

/* ==================== 继续观看 ==================== */
.continue-section {
  max-width: var(--wz-max-width);
  margin: 0 auto;
  padding: var(--wz-space-xl) var(--wz-space-xl) 0;
}
.continue-inner {
  min-width: 0;
}
.continue-row {
  margin-top: var(--wz-space-md);
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: var(--wz-space-md);
}
.continue-card {
  cursor: pointer;
  min-width: 0;
}
.continue-poster-wrap {
  position: relative;
  aspect-ratio: 2 / 3;
  border-radius: var(--wz-radius);
  overflow: hidden;
  background: var(--wz-bg-placeholder);
  transition: transform var(--wz-duration) var(--wz-ease);
}
.continue-card:hover .continue-poster-wrap {
  transform: translateY(-4px);
  box-shadow: var(--wz-shadow-lg);
}
.continue-poster {
  width: 100%;
  height: 100%;
  display: block;
}
.continue-mask {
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
.continue-card:hover .continue-mask {
  opacity: 1;
}
.play-circle {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.92);
  color: #111;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
}
/* 进度条贴在海报底部：一眼看出看到哪儿了 */
.progress-track {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 4px;
  background: rgba(255, 255, 255, 0.25);
  z-index: 2;
}
.progress-fill {
  height: 100%;
  background: var(--wz-brand);
  transition: width 0.3s ease;
}
.continue-name {
  margin-top: 8px;
  font-size: var(--wz-font-sm);
  color: var(--wz-text-primary);
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 1;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
.continue-progress-text {
  margin-top: 2px;
  font-size: 12px;
  color: var(--wz-text-placeholder);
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

/* ==================== 影片列表 ==================== */
.content-section {
  max-width: var(--wz-max-width);
  margin: 0 auto;
  padding: var(--wz-space-xl) var(--wz-space-xl) var(--wz-space-xxl);
}
.filter-bar {
  display: flex;
  align-items: center;
  gap: var(--wz-space-md);
  flex-wrap: wrap;
  margin-bottom: var(--wz-space-lg);
}
.section-title {
  font-size: var(--wz-font-xl);
  font-weight: 600;
  color: var(--wz-text-primary);
  margin: 0;
  flex: none;
}
.tag-list {
  display: flex;
  gap: var(--wz-space-sm);
  flex-wrap: wrap;
}
.tag-btn {
  padding: 5px 15px;
  border: 1px solid var(--wz-border);
  border-radius: var(--wz-radius-full);
  background: transparent;
  color: var(--wz-text-secondary);
  font-size: var(--wz-font);
  cursor: pointer;
  transition: all var(--wz-duration) var(--wz-ease);
  &:hover {
    color: var(--wz-text-primary);
    border-color: var(--wz-border-strong);
  }
  &.active {
    background: var(--wz-brand);
    border-color: var(--wz-brand);
    color: #fff;
    font-weight: 600;
  }
}

/* 海报网格：统一 2:3 比例，响应式 */
.movie-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: var(--wz-space-md) var(--wz-space);
}
.movie-card {
  cursor: pointer;
}
.poster-wrap {
  position: relative;
  width: 100%;
  aspect-ratio: 2 / 3;
  border-radius: var(--wz-radius);
  overflow: hidden;
  background: var(--wz-bg-placeholder);
  transition: transform var(--wz-duration) var(--wz-ease),
    box-shadow var(--wz-duration) var(--wz-ease);
}
.movie-card:hover .poster-wrap {
  transform: translateY(-5px);
  box-shadow: var(--wz-shadow-lg);
}
.poster {
  width: 100%;
  height: 100%;
}
.corner-vip {
  position: absolute;
  top: 0;
  right: 0;
  padding: 2px 7px;
  background: var(--wz-vip);
  color: #fff;
  font-size: var(--wz-font-xs);
  font-weight: 700;
  border-bottom-left-radius: var(--wz-radius);
}
.corner-score {
  position: absolute;
  bottom: 6px;
  right: 6px;
  padding: 1px 7px;
  border-radius: var(--wz-radius-sm);
  background: rgba(0, 0, 0, 0.65);
  color: #ffc107;
  font-size: var(--wz-font-sm);
  font-weight: 700;
  z-index: 2;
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
}
.movie-card:hover .hover-mask {
  opacity: 1;
}
.play-circle {
  width: 44px;
  height: 44px;
  border-radius: 50%;
  background: rgba(251, 114, 153, 0.9);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: var(--wz-font-md);
  box-shadow: var(--wz-shadow-brand);
}
.bottom-mask {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 48px;
  background: linear-gradient(
    360deg,
    rgba(0, 0, 0, 0.5) 0%,
    rgba(0, 0, 0, 0) 100%
  );
  pointer-events: none;
}
.card-title {
  margin-top: var(--wz-space-sm);
  font-size: var(--wz-font);
  color: var(--wz-text-regular);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.movie-card:hover .card-title {
  color: var(--wz-brand);
}

/* 加载状态 */
.loading-block {
  height: 60px;
  margin-top: var(--wz-space-lg);
}
.finish-tip {
  margin-top: var(--wz-space-lg);
  text-align: center;
  font-size: var(--wz-font-sm);
  color: var(--wz-text-placeholder);
}

/* ==================== 响应式 ==================== */
@media (max-width: 768px) {
  /* 续播在手机上改为横向滑动：一屏能看到多个，又不占太多竖向空间 */
  .continue-section {
    padding: var(--wz-space-md) 0 0;
  }
  .continue-inner {
    padding-left: var(--wz-space-md);
  }
  .continue-row {
    display: flex;
    gap: 10px;
    overflow-x: auto;
    padding-right: var(--wz-space-md);
    scroll-snap-type: x mandatory;
    scrollbar-width: none;
    &::-webkit-scrollbar {
      display: none;
    }
  }
  .continue-card {
    flex: 0 0 104px;
    scroll-snap-align: start;
  }
  .hero-section {
    height: 320px;
  }
  .hero-content {
    gap: var(--wz-space-md);
    padding: 0 var(--wz-space-md);
  }
  .poster-img {
    width: 112px;
    height: 160px;
  }
  .hero-title {
    font-size: var(--wz-font-xl);
  }
  .content-section {
    padding: var(--wz-space-md) var(--wz-space-md) var(--wz-space-xl);
  }
  .movie-grid {
    grid-template-columns: repeat(auto-fill, minmax(110px, 1fr));
    gap: var(--wz-space) var(--wz-space-sm);
  }
}
</style>
