<template>
  <div class="history-page">
    <div class="page-head">
      <h2 class="page-title">观看历史</h2>
      <div class="head-actions">
        <el-button v-if="list.length" text type="danger" :icon="Delete" @click="clearAll">
          清空历史
        </el-button>
      </div>
    </div>

    <div v-if="list.length" class="history-list">
      <div
        v-for="item in list"
        :key="item.movieMd5"
        class="history-item"
        @click="goDetail(item)"
      >
        <div class="poster-wrap">
          <el-image :src="item.mainPoster" fit="cover" class="poster" lazy>
            <template #error>
              <div class="poster-fallback">暂无海报</div>
            </template>
          </el-image>
          <span v-if="item.isVip" class="corner-vip">VIP</span>
          <!-- 已看完的影片展示"已看完"标记 -->
          <span v-if="isFinished(item)" class="finished-tag">已看完</span>
        </div>
        <div class="info">
          <div class="name" :title="item.movieName">{{ item.movieName }}</div>
          <div class="time">最近观看：{{ formatTime(item.lastWatchTime) }}</div>
          <div class="progress-row">
            <el-progress
              :percentage="item.percent || 0"
              :stroke-width="6"
              :show-text="false"
              color="#fb7299"
              class="progress"
            />
            <span class="progress-text">{{ formatDuration(item.progressSeconds) }}</span>
          </div>
          <div class="actions">
            <el-button size="small" type="primary" round @click.stop="goPlay(item)">
              继续观看
            </el-button>
            <el-button
              size="small"
              text
              type="danger"
              :icon="Delete"
              @click.stop="removeOne(item)"
            >
              删除
            </el-button>
          </div>
        </div>
      </div>
    </div>

    <el-empty v-else-if="!loading" description="暂无观看历史">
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
import { getHistoryList, removeHistory, clearHistory } from '@/api/interaction'

const router = useRouter()
const list = ref<any[]>([])
const loading = ref(false)
const total = ref(0)
const pageNum = ref(1)
const pageSize = 20

async function load(page = 1) {
  loading.value = true
  try {
    const res: any = await getHistoryList({ pageNum: page, pageSize })
    if (res?.data?.code === 200) {
      const data = res.data.data
      list.value = data?.list || []
      total.value = Number(data?.total) || 0
      pageNum.value = page
    }
  } catch {
    ElMessage.error('加载观看历史失败')
  } finally {
    loading.value = false
  }
}

async function removeOne(item: any) {
  try {
    const res: any = await removeHistory(item.movieMd5)
    if (res?.data?.code === 200) {
      ElMessage.success('已删除')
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
    await ElMessageBox.confirm('确定清空全部观看历史吗？此操作不可恢复', '提示', {
      type: 'warning',
      confirmButtonText: '确定',
      cancelButtonText: '取消'
    })
  } catch {
    return
  }
  try {
    const res: any = await clearHistory()
    if (res?.data?.code === 200) {
      ElMessage.success('已清空观看历史')
      list.value = []
      total.value = 0
    } else {
      ElMessage.warning(res?.data?.msg || '操作失败')
    }
  } catch {
    ElMessage.error('操作失败，请稍后重试')
  }
}

function isFinished(item: any) {
  const dur = Number(item?.durationSeconds) || 0
  const prog = Number(item?.progressSeconds) || 0
  return dur > 0 && prog >= dur - 30
}

function formatDuration(seconds: number) {
  const s = Number(seconds) || 0
  if (s <= 0) return '未开始'
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  if (h > 0) return `${h}时${m}分`
  return `${m}分钟`
}

function formatTime(time: string) {
  if (!time) return '-'
  const d = new Date(time)
  if (isNaN(d.getTime())) return time
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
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

function goPlay(item: any) {
  router.push({
    path: `/play/${item.movieMd5}`,
    query: {
      name: item.movieName,
      poster: item.mainPoster,
      vip: String(item.isVip),
      resume: '1'
    }
  })
}

onMounted(() => load(1))
</script>

<style scoped lang="scss">
.history-page {
  padding: 24px 32px 40px;
  max-width: 1100px;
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
.head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}
.history-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.history-item {
  display: flex;
  gap: 16px;
  padding: 14px;
  background: var(--wz-bg-card, #1c1c1c);
  border-radius: 12px;
  cursor: pointer;
  transition: background 0.2s ease, transform 0.2s ease;
}
.history-item:hover {
  background: rgba(255, 255, 255, 0.06);
  transform: translateY(-2px);
}
.poster-wrap {
  position: relative;
  width: 130px;
  height: 180px;
  flex-shrink: 0;
  border-radius: 8px;
  overflow: hidden;
  background: var(--wz-bg-placeholder, #242430);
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
  border-bottom-left-radius: 8px;
}
.finished-tag {
  position: absolute;
  bottom: 0;
  left: 0;
  right: 0;
  padding: 3px 0;
  text-align: center;
  font-size: 12px;
  color: #fff;
  background: rgba(0, 0, 0, 0.6);
}
.info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  justify-content: center;
}
.name {
  font-size: 16px;
  font-weight: 600;
  color: #fff;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.time {
  margin-top: 6px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.5);
}
.progress-row {
  margin-top: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
}
.progress {
  flex: 1;
  min-width: 0;
}
.progress-text {
  font-size: 12px;
  color: rgba(255, 255, 255, 0.6);
  white-space: nowrap;
}
.actions {
  margin-top: 14px;
  display: flex;
  align-items: center;
  gap: 8px;
}
.pager {
  margin-top: 24px;
  display: flex;
  justify-content: center;
}
</style>
