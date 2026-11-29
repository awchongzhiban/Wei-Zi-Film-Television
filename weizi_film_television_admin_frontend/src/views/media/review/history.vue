<template>
  <div class="review-history">
    <!-- 统计卡片 -->
    <el-row :gutter="14" class="stat-row">
      <el-col :span="4">
        <el-card shadow="never" class="stat-card pending">
          <div class="stat-label">待审核</div>
          <div class="stat-value">{{ stats.pendingCount ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="never" class="stat-card approved">
          <div class="stat-label">已通过</div>
          <div class="stat-value">{{ stats.statusCount?.APPROVED ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="never" class="stat-card rejected">
          <div class="stat-label">已驳回</div>
          <div class="stat-value">{{ stats.statusCount?.REJECTED ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">今日提交</div>
          <div class="stat-value">{{ stats.todaySubmitted ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">今日处理</div>
          <div class="stat-value">{{ stats.todayReviewed ?? 0 }}</div>
        </el-card>
      </el-col>
      <el-col :span="4">
        <el-card shadow="never" class="stat-card">
          <div class="stat-label">平均处理时长</div>
          <div class="stat-value">
            {{ stats.avgHours ?? 0 }}<span class="unit">小时</span>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 查询条件 -->
    <el-form :inline="true" class="query-form">
      <el-form-item label="目标类型">
        <el-select v-model="queryForm.targetType" clearable style="width: 120px">
          <el-option label="内容" value="CONTENT" />
          <el-option label="剧集" value="EPISODE" />
        </el-select>
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryForm.status" clearable style="width: 120px">
          <el-option label="待审核" value="PENDING" />
          <el-option label="已通过" value="APPROVED" />
          <el-option label="已驳回" value="REJECTED" />
        </el-select>
      </el-form-item>
      <el-form-item label="关键字">
        <el-input
          v-model="queryForm.keyword"
          clearable
          placeholder="备注/目标ID/提交人"
          style="width: 180px"
        />
      </el-form-item>
      <el-form-item label="提交时间">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD HH:mm:ss"
          :default-time="defaultRangeTime"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          style="width: 250px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
      </el-form-item>
    </el-form>

    <!-- 列表 -->
    <el-table v-loading="loading" :data="list" border>
      <el-table-column prop="reviewId" label="审核ID" width="90" />
      <el-table-column label="目标" width="140">
        <template #default="scope">
          {{ targetTypeLabel(scope.row.targetType) }} #{{ scope.row.targetId }}
        </template>
      </el-table-column>
      <el-table-column label="提交人" width="120">
        <template #default="scope">
          {{ scope.row.submitterName || scope.row.submitterAdminId || "-" }}
        </template>
      </el-table-column>
      <el-table-column prop="submitRemark" label="提交备注" min-width="180" show-overflow-tooltip />
      <el-table-column label="审核范围" width="100">
        <template #default="scope">
          <el-tag size="small" :type="scope.row.reviewScope === 'FULL' ? 'danger' : 'info'">
            {{ scope.row.reviewScope === "FULL" ? "全量" : "增量" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="scope">
          <el-tag size="small" :type="statusTagType(scope.row.status)">
            {{ statusLabel(scope.row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="审核人" width="120">
        <template #default="scope">
          {{ scope.row.reviewerName || scope.row.reviewerAdminId || "-" }}
        </template>
      </el-table-column>
      <el-table-column prop="reviewRemark" label="审核意见" min-width="200" show-overflow-tooltip />
      <el-table-column label="催审" width="80">
        <template #default="scope">
          <span :class="{ 'remind-high': (scope.row.remindCount ?? 0) > 0 }">
            {{ scope.row.remindCount ?? 0 }} 次
          </span>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="提交时间" width="170" />
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="handleOpenDetail(scope.row)">
            查看详情
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      class="pagination"
      v-model:current-page="queryForm.pageNum"
      v-model:page-size="queryForm.pageSize"
      :total="total"
      :page-sizes="[10, 20, 50]"
      layout="total, sizes, prev, pager, next, jumper"
      @size-change="loadList"
      @current-change="loadList"
    />

    <!-- 详情弹窗：复用待审页面的展示结构 -->
    <el-dialog v-model="detailVisible" title="审核详情" width="1000px">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="审核ID">
          {{ detailData.task?.reviewId || "-" }}
        </el-descriptions-item>
        <el-descriptions-item label="状态">
          {{ statusLabel(detailData.task?.status) }}
        </el-descriptions-item>
        <el-descriptions-item label="提交人">
          {{ detailData.task?.submitterName || detailData.task?.submitterAdminId || "-" }}
        </el-descriptions-item>
        <el-descriptions-item label="审核人">
          {{ detailData.task?.reviewerName || detailData.task?.reviewerAdminId || "-" }}
        </el-descriptions-item>
      </el-descriptions>

      <el-divider>字段变更</el-divider>
      <el-table :data="diffRows" border size="small" max-height="260">
        <el-table-column prop="field" label="字段" width="160" />
        <el-table-column prop="before" label="变更前" min-width="260" show-overflow-tooltip />
        <el-table-column prop="after" label="变更后" min-width="260" show-overflow-tooltip />
      </el-table>

      <el-divider>审核日志</el-divider>
      <el-table :data="detailData.logs || []" border size="small" max-height="240">
        <el-table-column prop="action" label="动作" width="110" />
        <el-table-column prop="operatorName" label="操作人" width="120" />
        <el-table-column prop="actionRemark" label="备注" min-width="260" />
        <el-table-column prop="createTime" label="时间" width="170" />
      </el-table>

      <el-divider>内容预览</el-divider>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="名称">{{ previewData.title || "-" }}</el-descriptions-item>
        <el-descriptions-item label="原始名称">
          {{ previewData.originalTitle || "-" }}
        </el-descriptions-item>
      </el-descriptions>
      <div style="margin-top: 10px">
        <div style="font-weight: 600; margin-bottom: 8px">简介</div>
        <el-input :model-value="previewData.description || '-'" type="textarea" :rows="3" readonly />
      </div>
      <div v-if="previewData.mainPosterUrl" style="margin-top: 12px">
        <div style="font-weight: 600; margin-bottom: 6px">主海报</div>
        <el-image :src="previewData.mainPosterUrl" fit="cover" style="width: 150px; height: 210px" />
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from "vue";
import { ElMessage } from "element-plus";
import {
  getReviewHistoryList,
  getReviewStatistics,
  getReviewDetail
} from "@/api/review";

defineOptions({
  name: "ReviewHistory"
});

const loading = ref(false);
const list = ref<any[]>([]);
const total = ref(0);
const stats = ref<any>({});
const dateRange = ref<any>(null);
const detailVisible = ref(false);
const detailData = ref<any>({ task: {}, logs: [] });
const diffRows = ref<any[]>([]);
const previewData = ref<any>({});

// 日期范围默认覆盖整天：开始 00:00:00，结束 23:59:59
const defaultRangeTime = [
  new Date(2000, 1, 1, 0, 0, 0),
  new Date(2000, 1, 1, 23, 59, 59)
];

const queryForm = reactive({
  targetType: "",
  status: "",
  keyword: "",
  pageNum: 1,
  pageSize: 10
});

async function loadStats() {
  try {
    const res: any = await getReviewStatistics({
      targetType: queryForm.targetType || undefined
    });
    if (res?.code === 200) {
      stats.value = res.data || {};
    }
  } catch {
    // 统计失败不阻塞列表
  }
}

async function loadList() {
  loading.value = true;
  try {
    const params: any = {
      pageNum: queryForm.pageNum,
      pageSize: queryForm.pageSize
    };
    if (queryForm.targetType) params.targetType = queryForm.targetType;
    if (queryForm.status) params.status = queryForm.status;
    if (queryForm.keyword) params.keyword = queryForm.keyword;
    if (dateRange.value && dateRange.value.length === 2) {
      params.startTime = dateRange.value[0];
      params.endTime = dateRange.value[1];
    }
    const res: any = await getReviewHistoryList(params);
    if (res?.code === 200 && res.data) {
      list.value = res.data.list || [];
      total.value = res.data.total || 0;
    }
  } catch {
    ElMessage.error("加载审核历史失败");
  } finally {
    loading.value = false;
  }
}

function handleQuery() {
  queryForm.pageNum = 1;
  loadList();
  loadStats();
}

function handleReset() {
  queryForm.targetType = "";
  queryForm.status = "";
  queryForm.keyword = "";
  queryForm.pageNum = 1;
  dateRange.value = null;
  loadList();
  loadStats();
}

async function handleOpenDetail(row: any) {
  try {
    const res: any = await getReviewDetail({ reviewId: row.reviewId });
    if (res?.code !== 200 || !res.data) {
      ElMessage.error(res?.msg || "获取详情失败");
      return;
    }
    detailData.value = res.data;
    const changes = res.data?.diff?.changes || {};
    diffRows.value = Object.keys(changes).map((key: string) => ({
      field: key,
      before: changes[key]?.before == null ? "" : String(changes[key]?.before),
      after: changes[key]?.after == null ? "" : String(changes[key]?.after)
    }));
    previewData.value = res.data?.preview || {};
    detailVisible.value = true;
  } catch {
    ElMessage.error("获取详情失败");
  }
}

function targetTypeLabel(type: string) {
  return type === "EPISODE" ? "剧集" : "内容";
}

function statusLabel(status: string) {
  return (
    { PENDING: "待审核", APPROVED: "已通过", REJECTED: "已驳回" }[status] ||
    status ||
    "-"
  );
}

function statusTagType(status: string) {
  return status === "PENDING"
    ? "warning"
    : status === "APPROVED"
      ? "success"
      : "danger";
}

onMounted(() => {
  loadList();
  loadStats();
});
</script>

<style scoped lang="scss">
.review-history {
  padding: 16px;
}
.stat-row {
  margin-bottom: 14px;
}
.stat-card {
  :deep(.el-card__body) {
    padding: 12px 14px;
  }
  .stat-label {
    font-size: 12px;
    color: #909399;
  }
  .stat-value {
    font-size: 22px;
    font-weight: 700;
    margin-top: 4px;
    .unit {
      font-size: 12px;
      font-weight: 400;
      color: #909399;
      margin-left: 3px;
    }
  }
  &.pending .stat-value {
    color: #e6a23c;
  }
  &.approved .stat-value {
    color: #67c23a;
  }
  &.rejected .stat-value {
    color: #f56c6c;
  }
}
.query-form {
  :deep(.el-form-item) {
    margin-bottom: 10px;
  }
}
.pagination {
  margin-top: 14px;
  justify-content: flex-end;
}
.remind-high {
  color: #f56c6c;
  font-weight: 600;
}
</style>
