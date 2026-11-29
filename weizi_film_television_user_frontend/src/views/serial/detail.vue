<template>
  <el-container class="serial-detail" v-loading="loading">
    <el-main v-if="detail">
      <div class="back-row">
        <el-button text :icon="ArrowLeft" @click="goBack">返回剧集列表</el-button>
      </div>

      <div class="detail-top">
        <div class="poster">
          <img :src="detail.mainPosterUrl || ''" :alt="detail.title" />
          <span v-if="detail.isVipOnly" class="vip-style">VIP</span>
        </div>
        <div class="info">
          <h1 class="title">{{ detail.title }}</h1>
          <div class="meta">
            <span v-if="detail.releaseYear">{{ detail.releaseYear }}</span>
            <span v-if="detail.region"> · {{ detail.region }}</span>
            <span v-if="detail.contentType"> · {{ detail.contentType }}</span>
          </div>
          <p class="desc">{{ detail.description || "暂无简介" }}</p>
        </div>
      </div>

      <div class="episode-block">
        <div class="block-title">分集列表（共 {{ episodeTotal }} 集）</div>
        <div v-if="episodes.length" class="episode-grid">
          <div
            v-for="ep in episodes"
            :key="ep.episodeId"
            class="episode-item"
            @click="playEpisode(ep)"
          >
            <div class="ep-no">第 {{ ep.episodeNo }} 集</div>
            <div class="ep-title" :title="ep.episodeTitle">{{ ep.episodeTitle || "未命名" }}</div>
            <span v-if="ep.isVipOnly" class="ep-vip">VIP</span>
          </div>
        </div>
        <el-empty v-else description="暂无分集" />
        <div v-if="episodeHasMore" class="load-more">
          <el-button :loading="epLoading" @click="loadMoreEpisodes">加载更多分集</el-button>
        </div>
      </div>
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ArrowLeft } from "@element-plus/icons-vue";
import { getContentDetail, getEpisodeList, getEpisodeDetail } from "@/api/content/index";

const route = useRoute();
const router = useRouter();

const detail = ref<any>(null);
const loading = ref(false);
const episodes = ref<any[]>([]);
const episodeTotal = ref(0);
const epPageNum = ref(1);
const epPageSize = 60;
const epLoading = ref(false);

const episodeHasMore = computed(
  () => episodeTotal.value === 0 || episodes.value.length < episodeTotal.value
);

async function loadDetail() {
  loading.value = true;
  try {
    const contentId = route.params.contentId as string;
    detail.value = await getContentDetail(contentId);
    await loadEpisodes(true);
  } finally {
    loading.value = false;
  }
}

async function loadEpisodes(reset: boolean) {
  const contentId = route.params.contentId as string;
  if (reset) {
    epPageNum.value = 1;
    episodes.value = [];
  } else {
    epLoading.value = true;
  }
  try {
    const res: any = await getEpisodeList({
      contentId,
      pageNum: epPageNum.value,
      pageSize: epPageSize
    });
    const records = res?.list || [];
    episodeTotal.value = res?.total || 0;
    episodes.value.push(...records);
  } finally {
    epLoading.value = false;
  }
}

function loadMoreEpisodes() {
  epPageNum.value += 1;
  loadEpisodes(false);
}

async function playEpisode(ep: any) {
  // 单集播放 md5 在 getEpisodeDetail 的 uploadedMovieMd5List 中
  const full: any = await getEpisodeDetail(ep.episodeId);
  const md5List: string[] = full?.uploadedMovieMd5List || [];
  const md5 = md5List[0];
  if (!md5) {
    ElMessage.warning("该分集暂无可播放资源");
    return;
  }
  router.push({
    path: `/play/${md5}`,
    query: { name: ep.episodeTitle || detail.value?.title, poster: detail.value?.mainPosterUrl, vip: ep.isVipOnly ? "1" : "0" }
  });
}

function goBack() {
  router.push("/serial");
}

onMounted(loadDetail);
</script>

<style scoped>
.serial-detail {
  background: #0f0f12;
  min-height: 100vh;
  color: #e8e8e8;
}
.back-row {
  padding: 16px 28px 0;
}
.detail-top {
  display: flex;
  gap: 28px;
  padding: 16px 28px 8px;
}
.poster {
  position: relative;
  width: 220px;
  height: 300px;
  border-radius: 10px;
  overflow: hidden;
  flex-shrink: 0;
  background: #1c1c20;
}
.poster img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.vip-style {
  position: absolute;
  top: 10px;
  right: 10px;
  background: linear-gradient(135deg, #f7c948, #e6a23c);
  color: #1a1a1a;
  font-size: 12px;
  font-weight: 700;
  padding: 2px 8px;
  border-radius: 4px;
}
.info {
  flex: 1;
}
.title {
  font-size: 26px;
  margin: 0 0 8px;
}
.meta {
  color: #9a9a9a;
  font-size: 14px;
  margin-bottom: 14px;
}
.desc {
  line-height: 1.7;
  color: #cfcfcf;
  font-size: 14px;
  max-width: 760px;
}
.episode-block {
  padding: 16px 28px 40px;
}
.block-title {
  font-size: 18px;
  font-weight: 600;
  margin-bottom: 16px;
}
.episode-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.episode-item {
  position: relative;
  width: 150px;
  padding: 12px;
  border-radius: 8px;
  background: #1c1c20;
  cursor: pointer;
  transition: background 0.2s;
}
.episode-item:hover {
  background: #2a2a30;
}
.ep-no {
  font-size: 14px;
  font-weight: 600;
  color: #fff;
}
.ep-title {
  font-size: 12px;
  color: #9a9a9a;
  margin-top: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.ep-vip {
  position: absolute;
  top: 8px;
  right: 8px;
  background: #e6a23c;
  color: #1a1a1a;
  font-size: 11px;
  font-weight: 700;
  padding: 0 5px;
  border-radius: 3px;
}
.load-more {
  text-align: center;
  margin-top: 20px;
}
</style>
