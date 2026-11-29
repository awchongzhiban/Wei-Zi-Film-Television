<template>
  <div class="actor-list-page">
    <!-- 头部 -->
    <div class="page-header">
      <h1 class="page-title">人物库</h1>
      <p class="page-sub">导演 · 演员 · 编剧 · 制片</p>
    </div>

    <!-- 筛选 -->
    <div class="filter-bar">
      <el-input
        v-model="keyword"
        class="search-input"
        placeholder="搜索人物姓名"
        clearable
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>

      <div class="filter-group">
        <span class="filter-label">身份</span>
        <button
          v-for="r in ROLE_OPTIONS"
          :key="r.value"
          class="filter-btn"
          :class="{ active: roleType === r.value }"
          @click="changeRole(r.value)"
        >
          {{ r.label }}
        </button>
      </div>

      <div class="filter-group">
        <span class="filter-label">排序</span>
        <button
          v-for="s in SORT_OPTIONS"
          :key="s.value"
          class="filter-btn"
          :class="{ active: orderBy === s.value }"
          @click="changeSort(s.value)"
        >
          {{ s.label }}
        </button>
      </div>
    </div>

    <!-- 列表 -->
    <div v-loading="loading" class="actor-grid">
      <div
        v-for="a in list"
        :key="a.actorId"
        class="actor-card"
        @click="goActor(a.actorId)"
      >
        <div class="avatar-wrap">
          <el-image v-if="a.avatarUrl" :src="a.avatarUrl" fit="cover" class="avatar" lazy>
            <template #error>
              <div class="avatar-fallback">{{ (a.name || "?").slice(0, 1) }}</div>
            </template>
          </el-image>
          <div v-else class="avatar-fallback">{{ (a.name || "?").slice(0, 1) }}</div>
        </div>
        <div class="card-body">
          <div class="actor-name" :title="a.name">{{ a.name }}</div>
          <div v-if="a.nameEn" class="actor-en">{{ a.nameEn }}</div>
          <div class="actor-meta">
            <span v-if="a.contentCount" class="meta-chip">
              {{ a.contentCount }} 部作品
            </span>
            <span v-else class="meta-chip dim">暂无作品</span>
          </div>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && list.length === 0" description="没有找到相关人物" />

    <!-- 分页 -->
    <el-pagination
      v-if="total > 0"
      class="pagination"
      v-model:current-page="pageNum"
      v-model:page-size="pageSize"
      :total="total"
      :page-sizes="[24, 48, 96]"
      layout="total, sizes, prev, pager, next, jumper"
      @size-change="handleSizeChange"
      @current-change="loadList"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from "vue";
import { useRouter } from "vue-router";
import { Search } from "@element-plus/icons-vue";
import { getActorPage, type ActorInfo, type ActorQuery } from "@/api/actor";

const router = useRouter();

const ROLE_OPTIONS = [
  { label: "全部", value: "" },
  { label: "导演", value: "DIRECTOR" },
  { label: "演员", value: "ACTOR" },
  { label: "编剧", value: "WRITER" },
  { label: "制片", value: "PRODUCER" }
];

const SORT_OPTIONS = [
  { label: "推荐", value: "" },
  { label: "热门", value: "contentCount" },
  { label: "姓名", value: "name" }
];

const list = ref<ActorInfo[]>([]);
const total = ref(0);
const loading = ref(false);
const keyword = ref("");
const roleType = ref("");
const orderBy = ref("");
const pageNum = ref(1);
const pageSize = ref(24);

async function loadList() {
  loading.value = true;
  try {
    const params: ActorQuery = {
      pageNum: pageNum.value,
      pageSize: pageSize.value
    };
    if (keyword.value.trim()) params.name = keyword.value.trim();
    if (roleType.value) params.roleType = roleType.value;
    if (orderBy.value) params.orderBy = orderBy.value;

    const res: any = await getActorPage(params);
    if (res?.data?.code === 200 && res.data.data) {
      list.value = res.data.data.list || [];
      total.value = res.data.data.total || 0;
    } else {
      list.value = [];
      total.value = 0;
    }
  } catch {
    list.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  pageNum.value = 1;
  loadList();
}

function changeRole(value: string) {
  roleType.value = value;
  pageNum.value = 1;
  loadList();
}

function changeSort(value: string) {
  orderBy.value = value;
  pageNum.value = 1;
  loadList();
}

function handleSizeChange() {
  pageNum.value = 1;
  loadList();
}

function goActor(actorId?: number) {
  if (!actorId) return;
  router.push(`/actor/${actorId}`);
}

onMounted(() => {
  loadList();
});
</script>

<style scoped lang="scss">
.actor-list-page {
  padding: var(--wz-space-xl) var(--wz-space-xl) var(--wz-space-xxl);
  max-width: var(--wz-max-width);
  margin: 0 auto;
  min-height: 100%;
  box-sizing: border-box;
}

/* ====== 头部 ====== */
.page-header {
  margin-bottom: var(--wz-space-lg);
}
.page-title {
  font-size: var(--wz-font-xxl);
  font-weight: 700;
  color: var(--wz-text-primary);
  margin: 0;
}
.page-sub {
  margin-top: 4px;
  font-size: var(--wz-font);
  color: var(--wz-text-secondary);
}

/* ====== 筛选 ====== */
.filter-bar {
  display: flex;
  align-items: center;
  gap: var(--wz-space-lg);
  flex-wrap: wrap;
  padding: var(--wz-space-md);
  background: var(--wz-bg-surface);
  border-radius: var(--wz-radius-lg);
  margin-bottom: var(--wz-space-lg);
  box-shadow: var(--wz-shadow-sm);
}
.search-input {
  width: 220px;
}
.filter-group {
  display: flex;
  align-items: center;
  gap: var(--wz-space-sm);
  flex-wrap: wrap;
}
.filter-label {
  font-size: var(--wz-font);
  color: var(--wz-text-secondary);
  flex: none;
}
.filter-btn {
  padding: 5px 14px;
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

/* ====== 网格 ====== */
.actor-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: var(--wz-space-md);
  min-height: 120px;
}
.actor-card {
  background: var(--wz-bg-surface);
  border-radius: var(--wz-radius-lg);
  overflow: hidden;
  cursor: pointer;
  transition: transform var(--wz-duration) var(--wz-ease),
    box-shadow var(--wz-duration) var(--wz-ease);
  &:hover {
    transform: translateY(-4px);
    box-shadow: var(--wz-shadow-lg);
  }
}
.avatar-wrap {
  width: 100%;
  aspect-ratio: 1 / 1;
  background: var(--wz-bg-placeholder);
}
.avatar {
  width: 100%;
  height: 100%;
}
.avatar-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  background: linear-gradient(135deg, #2a2a40, #3a3a55);
  color: #fff;
  font-size: 34px;
  font-weight: 700;
}
.card-body {
  padding: var(--wz-space-sm) var(--wz-space) var(--wz-space);
}
.actor-name {
  font-size: var(--wz-font);
  font-weight: 600;
  color: var(--wz-text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.actor-en {
  margin-top: 2px;
  font-size: var(--wz-font-xs);
  color: var(--wz-text-placeholder);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.actor-meta {
  margin-top: 6px;
}
.meta-chip {
  display: inline-block;
  padding: 1px 8px;
  border-radius: var(--wz-radius-full);
  background: var(--wz-brand-soft);
  color: var(--wz-brand);
  font-size: var(--wz-font-xs);
  &.dim {
    background: var(--wz-bg-hover);
    color: var(--wz-text-placeholder);
  }
}

/* ====== 分页 ====== */
.pagination {
  margin-top: var(--wz-space-xl);
  justify-content: center;
}

/* ====== 响应式 ====== */
@media (max-width: 768px) {
  .actor-list-page {
    padding: var(--wz-space-md) var(--wz-space-md) var(--wz-space-xl);
  }
  .filter-bar {
    gap: var(--wz-space);
    padding: var(--wz-space);
  }
  .search-input {
    width: 100%;
  }
  .actor-grid {
    grid-template-columns: repeat(auto-fill, minmax(104px, 1fr));
    gap: var(--wz-space);
  }
}
</style>
