<template>
  <el-container class="serial-page">
    <el-main>
      <div class="page-head">
        <h2 class="page-title">剧集</h2>
        <el-button text :icon="ArrowLeft" @click="goHome">返回首页</el-button>
      </div>

      <div v-loading="loading" class="video-banner">
        <div
          v-for="item in list"
          :key="item.contentId"
          class="video-banner-item"
          @click="goDetail(item)"
        >
          <div class="item-pic">
            <img :src="item.mainPosterUrl || ''" :alt="item.title" />
            <span v-if="item.isVipOnly" class="vip-style">VIP</span>
          </div>
          <div class="video-name" :title="item.title">{{ item.title }}</div>
          <div class="video-sub">
            <span v-if="item.releaseYear">{{ item.releaseYear }}</span>
            <span v-if="item.region"> · {{ item.region }}</span>
          </div>
        </div>
      </div>

      <el-empty v-if="!loading && list.length === 0" description="暂无剧集" />

      <div v-if="hasMore" class="load-more">
        <el-button :loading="loadingMore" @click="loadMore">加载更多</el-button>
      </div>
    </el-main>
  </el-container>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from "vue";
import { useRouter } from "vue-router";
import { ArrowLeft } from "@element-plus/icons-vue";
import { getContentList } from "@/api/content/index";

const router = useRouter();
const list = ref<any[]>([]);
const loading = ref(false);
const loadingMore = ref(false);
const pageNum = ref(1);
const pageSize = 24;
const total = ref(0);

const hasMore = computed(() => total.value === 0 || list.value.length < total.value);

async function fetchData(reset: boolean) {
  if (reset) {
    loading.value = true;
    pageNum.value = 1;
  } else {
    loadingMore.value = true;
  }
  try {
    // 必须显式传 contentType='SERIES'：接口默认返回全部内容，
    // 不传会把电影也混进「剧集」页（后端 ContentPageParamDTO 支持该过滤）。
    const res: any = await getContentList({
      pageNum: pageNum.value,
      pageSize,
      contentType: "SERIES"
    });
    const records = res?.list || [];
    total.value = res?.total || 0;
    if (reset) {
      list.value = records;
    } else {
      list.value.push(...records);
    }
  } finally {
    loading.value = false;
    loadingMore.value = false;
  }
}

function loadMore() {
  pageNum.value += 1;
  fetchData(false);
}

function goHome() {
  router.push("/channel/choice");
}

function goDetail(item: any) {
  router.push(`/serial/${item.contentId}`);
}

onMounted(() => fetchData(true));
</script>

<style scoped>
.serial-page {
  background: #0f0f12;
  min-height: 100vh;
  color: #e8e8e8;
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 20px 28px 8px;
}
.page-title {
  font-size: 22px;
  font-weight: 600;
  margin: 0;
}
.video-banner {
  display: flex;
  flex-wrap: wrap;
  gap: 16px;
  padding: 16px 28px 28px;
}
.video-banner-item {
  width: 180px;
  cursor: pointer;
  transition: transform 0.2s;
}
.video-banner-item:hover {
  transform: translateY(-4px);
}
.item-pic {
  position: relative;
  width: 180px;
  height: 248px;
  border-radius: 8px;
  overflow: hidden;
  background: #1c1c20;
}
.item-pic img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}
.vip-style {
  position: absolute;
  top: 8px;
  right: 8px;
  background: linear-gradient(135deg, #f7c948, #e6a23c);
  color: #1a1a1a;
  font-size: 12px;
  font-weight: 700;
  padding: 1px 6px;
  border-radius: 4px;
}
.video-name {
  margin-top: 8px;
  font-size: 14px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.video-sub {
  font-size: 12px;
  color: #9a9a9a;
  margin-top: 2px;
}
.load-more {
  text-align: center;
  padding-bottom: 40px;
}
</style>
