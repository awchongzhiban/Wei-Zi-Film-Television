<template>
  <div class="fav-page">
    <div class="page-head">
      <h2 class="page-title">我的收藏</h2>
      <el-button
        v-if="list.length"
        text
        type="danger"
        :icon="Delete"
        @click="clearAll"
      >
        取消全部收藏
      </el-button>
    </div>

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
          <button class="fav-remove" @click.stop="removeOne(item)">
            <el-icon><Delete /></el-icon>
          </button>
        </div>
        <div class="card-title" :title="item.movieName">{{ item.movieName }}</div>
      </div>
    </div>

    <el-empty v-else-if="!loading" description="还没有收藏影片，去首页逛逛吧">
      <!-- 注意：路由表里配置的是 path: '' 重定向到 /channel/choice，
           直接 push('/') 会匹配不到（曾导致点"去首页"白屏）。 -->
      <el-button type="primary" @click="router.push('/channel/choice')">去首页看看</el-button>
    </el-empty>

    <div class="pager">
      <el-pagination
        v-if="total > pageSize"
        layout="prev, pager, next"
        :total="total"
        :page-size="pageSize"
        :current-page="pageNum"
        background
        @current-change="onPageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete } from '@element-plus/icons-vue'
import { getFavoriteList, removeFavorite } from '@/api/interaction'

const router = useRouter()
const list = ref<any[]>([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = 24

function hasRating(item: any) {
  const count = Number(item?.ratingCount) || 0
  const score = Number(item?.ratingScore) || 0
  return count > 0 && score > 0
}

function formatScore(score: any) {
  return (Number(score) || 0).toFixed(1)
}

async function load(page = 1) {
  loading.value = true
  try {
    const res: any = await getFavoriteList({ pageNum: page, pageSize })
    if (res?.data?.code === 200) {
      const data = res.data.data
      list.value = data?.list || []
      total.value = Number(data?.total) || 0
      pageNum.value = page
    }
  } catch {
    ElMessage.error('加载收藏列表失败')
  } finally {
    loading.value = false
  }
}

async function removeOne(item: any) {
  try {
    const res: any = await removeFavorite(item.movieMd5)
    if (res?.data?.code === 200) {
      ElMessage.success('已取消收藏')
      list.value = list.value.filter((i) => i.movieMd5 !== item.movieMd5)
      total.value = Math.max(0, total.value - 1)
    } else {
      ElMessage.warning(res?.data?.msg || '操作失败')
    }
  } catch {
    ElMessage.error('操作失败，请稍后重试')
  }
}

async function clearAll() {
  try {
    await ElMessageBox.confirm('确定取消全部收藏吗？', '提示', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  // 逐个调用后端接口（接口只支持单条删除）
  for (const item of list.value) {
    try {
      await removeFavorite(item.movieMd5)
    } catch { /* 忽略单条失败 */ }
  }
  ElMessage.success('已取消全部收藏')
  list.value = []
  total.value = 0
}

function onPageChange(page: number) {
  load(page)
  window.scrollTo(0, 0)
}

function goDetail(item: any) {
  router.push({
    path: `/detail/${item.movieMd5}`,
    query: { name: item.movieName, poster: item.mainPoster, id: item.movieId }
  })
}

onMounted(() => load(1))
</script>

<style scoped lang="scss">
.fav-page {
  padding: 24px 32px 40px;
  max-width: 1200px;
  margin: 0 auto;
}
.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}
.page-title {
  font-size: 20px;
  font-weight: 700;
  color: var(--wz-text-main, #fff);
  margin: 0;
}
.movie-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 14px 16px;
}
.movie-card {
  cursor: pointer;
}
.poster-wrap {
  position: relative;
  width: 100%;
  aspect-ratio: 2 / 3;
  border-radius: var(--wz-radius, 8px);
  overflow: hidden;
  background: var(--wz-bg-placeholder, #242430);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.movie-card:hover .poster-wrap {
  transform: translateY(-5px);
  box-shadow: var(--wz-shadow-lg, 0 8px 24px rgba(0, 0, 0, 0.4));
}
.poster {
  width: 100%;
  height: 100%;
}
.poster-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.4);
  font-size: 13px;
}
.corner-vip {
  position: absolute;
  top: 0;
  right: 0;
  padding: 2px 7px;
  background: var(--wz-vip, #e8a23a);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  border-bottom-left-radius: var(--wz-radius, 8px);
}
.corner-score {
  position: absolute;
  bottom: 6px;
  right: 6px;
  padding: 1px 7px;
  border-radius: 4px;
  background: rgba(0, 0, 0, 0.65);
  color: #ffc107;
  font-size: 13px;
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
  transition: opacity 0.2s ease;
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
  font-size: 16px;
}
.bottom-mask {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  height: 48px;
  background: linear-gradient(360deg, rgba(0, 0, 0, 0.5) 0%, rgba(0, 0, 0, 0) 100%);
  pointer-events: none;
}
.fav-remove {
  position: absolute;
  top: 6px;
  left: 6px;
  width: 28px;
  height: 28px;
  border: none;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  opacity: 0;
  transition: opacity 0.2s ease, background 0.2s ease;
  z-index: 3;
}
.movie-card:hover .fav-remove {
  opacity: 1;
}
.fav-remove:hover {
  background: rgba(220, 60, 60, 0.85);
}
.card-title {
  margin-top: 8px;
  font-size: 14px;
  color: var(--wz-text-regular, rgba(255, 255, 255, 0.85));
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.movie-card:hover .card-title {
  color: var(--wz-brand, #fb7299);
}
.pager {
  margin-top: 24px;
  display: flex;
  justify-content: center;
}
</style>
