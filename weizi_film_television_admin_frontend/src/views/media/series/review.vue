<template>
  <div>
    <el-form :inline="true" :model="queryForm">
      <el-form-item>
        <el-button type="primary" @click="handleQuery">刷新</el-button>
        <el-button
          v-if="showApprove"
          type="success"
          :disabled="!selectedReviewIds.length"
          @click="handleBatchApprove"
        >
          批量通过
        </el-button>
        <el-button
          v-if="showReject"
          type="danger"
          :disabled="!selectedReviewIds.length"
          @click="handleBatchReject"
        >
          批量驳回
        </el-button>
      </el-form-item>
    </el-form>

    <el-table
      :data="reviewList"
      border
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="52" />
      <el-table-column prop="reviewId" label="审核ID" width="100" />
      <el-table-column prop="targetType" label="目标类型" width="100" />
      <el-table-column prop="targetId" label="目标ID" width="100" />
      <el-table-column label="提交人" width="120">
        <template #default="scope">
          {{ scope.row.submitterName || scope.row.submitterAdminId || "-" }}
        </template>
      </el-table-column>
      <el-table-column prop="submitRemark" label="提交备注" min-width="240" />
      <el-table-column prop="createTime" label="提交时间" width="180" />
      <el-table-column label="操作" width="300" fixed="right">
        <template #default="scope">
          <el-button size="small" @click="handleOpenDetail(scope.row)">
            查看变更
          </el-button>
          <el-button
            v-if="showApprove"
            size="small"
            type="success"
            @click="handleApprove(scope.row)"
          >
            通过
          </el-button>
          <el-button
            v-if="showReject"
            size="small"
            type="danger"
            @click="handleReject(scope.row)"
          >
            驳回
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="detailVisible" title="审核变更详情" width="1100px">
      <el-descriptions :column="2" border>
        <el-descriptions-item label="审核ID">{{ detailData.task?.reviewId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="审核范围">{{ detailData.task?.reviewScope || '-' }}</el-descriptions-item>
        <el-descriptions-item label="提交人">{{ detailData.task?.submitterAdminId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ detailData.task?.status || '-' }}</el-descriptions-item>
      </el-descriptions>

      <el-divider>字段变更</el-divider>
      <el-table :data="diffRows" border size="small" max-height="300">
        <el-table-column prop="field" label="字段" width="180" />
        <el-table-column prop="before" label="变更前" min-width="280" show-overflow-tooltip />
        <el-table-column prop="after" label="变更后" min-width="280" show-overflow-tooltip />
      </el-table>

      <el-divider>审核日志</el-divider>
      <el-table :data="detailData.logs || []" border size="small" max-height="260">
        <el-table-column prop="action" label="动作" width="120" />
        <el-table-column prop="operatorName" label="操作人" width="120" />
        <el-table-column prop="actionRemark" label="备注" min-width="260" />
        <el-table-column prop="createTime" label="时间" width="180" />
      </el-table>

      <el-divider>内容预览</el-divider>
      <el-descriptions :column="2" border>
        <el-descriptions-item label="名称">{{ previewData.title || '-' }}</el-descriptions-item>
        <el-descriptions-item label="原始名称">{{ previewData.originalTitle || '-' }}</el-descriptions-item>
        <el-descriptions-item label="预定上架时间">{{ previewData.expectedOnlineTime || '-' }}</el-descriptions-item>
        <el-descriptions-item label="上映年份">{{ previewData.releaseYear || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div style="margin-top: 10px">
        <div style="font-weight: 600; margin-bottom: 8px">简介</div>
        <el-input :model-value="previewData.description || '-'" type="textarea" :rows="4" readonly />
      </div>
      <div style="display: flex; gap: 16px; margin-top: 12px; align-items: flex-start; flex-wrap: wrap">
        <div>
          <div style="font-weight: 600; margin-bottom: 6px">主海报</div>
          <el-image v-if="previewData.mainPosterUrl" :src="previewData.mainPosterUrl" fit="cover" style="width: 180px; height: 250px" />
          <el-empty v-else :image-size="60" description="未上传" />
        </div>
        <div style="min-width: 280px; flex: 1">
          <div style="font-weight: 600; margin-bottom: 6px">预告/图集链接</div>
          <el-link v-if="previewData.trailerUrl" :href="previewData.trailerUrl" target="_blank" type="primary">预告片</el-link>
          <div v-for="(url, idx) in previewGalleryList" :key="`${url}_${idx}`" style="margin-top: 6px">
            <el-link :href="url" target="_blank" type="primary">图集{{ idx + 1 }}</el-link>
          </div>
          <div v-if="!previewData.trailerUrl && !previewGalleryList.length" style="color: #909399">暂无</div>
        </div>
      </div>
    </el-dialog>

    <div style="margin-top: 12px; text-align: right">
      <el-pagination
        v-model:current-page="queryForm.pageNum"
        v-model:page-size="queryForm.pageSize"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="loadList"
      />
    </div>
  </div>
</template>

<script setup>
import { h, onMounted, ref } from "vue";
import { ElInput, ElMessage, ElMessageBox, ElOption, ElSelect } from "element-plus";
import {
  approveReview,
  approveReviewBatch,
  getPendingReviewList,
  getReviewDetail,
  getRejectReasons,
  rejectReview,
  rejectReviewBatch
} from "@/api/review";
import { hasAuth } from "@/router/utils";

const total = ref(0);
const reviewList = ref([]);

const showApprove = ref(false);
const showReject = ref(false);

const queryForm = ref({
  targetType: "EPISODE",
  pageNum: 1,
  pageSize: 10
});
const selectedReviewIds = ref([]);
const detailVisible = ref(false);
const detailData = ref({ task: {}, logs: [], snapshots: [], diff: {} });
const diffRows = ref([]);
const previewData = ref({});
const previewGalleryList = ref([]);
const rejectReasons = ref([]);

/** 加载常用驳回原因，供驳回弹窗快速选择 */
function loadRejectReasons() {
  getRejectReasons()
    .then(res => {
      if (res?.code === 200 && Array.isArray(res.data)) {
        rejectReasons.value = res.data;
      }
    })
    .catch(() => undefined);
}

function initAuth() {
  showApprove.value =
    hasAuth("admin:review:approve") ||
    hasAuth("admin:media:series:review:approve");
  showReject.value =
    hasAuth("admin:review:reject") ||
    hasAuth("admin:media:series:review:reject");
}

function loadList() {
  getPendingReviewList(queryForm.value).then(res => {
    if (res.code === 200 && res.data) {
      reviewList.value = (res.data.list || []).filter(
        item => item.targetType === "EPISODE"
      );
      total.value = res.data.total || reviewList.value.length;
    }
  });
}

function handleQuery() {
  queryForm.value.pageNum = 1;
  loadList();
}

function handleApprove(row) {
  approveReview({
    reviewId: row.reviewId,
    reviewRemark: "剧集审核通过"
  }).then(res => {
    if (res.code === 200) {
      ElMessage.success(res.msg || "审核通过");
      loadList();
    } else {
      ElMessage.error(res.msg || "审核失败");
    }
  });
}

function handleReject(row) {
  openRejectDialog("请输入驳回原因", reason => {
    rejectReview({
      reviewId: row.reviewId,
      reviewRemark: reason
    })
      .then(res => {
        if (res.code === 200) {
          ElMessage.success(res.msg || "已驳回");
          loadList();
        } else {
          ElMessage.error(res.msg || "驳回失败");
        }
      })
      .catch(() => undefined);
  });
}

/** 驳回原因输入：支持从常用原因快速选择，且必填 */
function openRejectDialog(title, onConfirm) {
  const reason = ref("");
  ElMessageBox({
    title,
    message: h("div", null, [
      h(
        "div",
        { style: "margin-bottom:8px; font-size:12px; color:#909399" },
        "可从常用原因快速选择，或手动填写具体修改建议（必填）"
      ),
      h(
        ElSelect,
        {
          modelValue: reason.value,
          placeholder: "选择常用驳回原因",
          clearable: true,
          filterable: true,
          style: "width: 100%; margin-bottom: 10px",
          onChange: val => {
            reason.value = val || "";
            const input = document.getElementById("reject-reason-input");
            if (input) input.value = reason.value;
          }
        },
        {
          default: () =>
            rejectReasons.value.map(item =>
              h(ElOption, { key: item, label: item, value: item })
            )
        }
      ),
      h(ElInput, {
        id: "reject-reason-input",
        modelValue: reason.value,
        type: "textarea",
        rows: 3,
        maxlength: 500,
        showWordLimit: true,
        placeholder: "请说明需要修改的内容",
        onInput: val => {
          reason.value = val;
        }
      })
    ]),
    showCancelButton: true,
    confirmButtonText: "确定驳回",
    cancelButtonText: "取消",
    beforeClose: (action, instance, done) => {
      if (action !== "confirm") {
        done();
        return;
      }
      const value = (reason.value || "").trim();
      if (!value) {
        ElMessage.warning("驳回原因不可为空");
        return;
      }
      if (value.length < 2) {
        ElMessage.warning("驳回原因过短，请填写具体修改建议");
        return;
      }
      done();
      onConfirm(value);
    }
  }).catch(() => undefined);
}

function handleSelectionChange(rows) {
  selectedReviewIds.value = (rows || []).map(item => item.reviewId);
}

function handleBatchApprove() {
  approveReviewBatch({
    reviewIdList: selectedReviewIds.value,
    reviewRemark: "剧集批量审核通过"
  }).then(res => {
    if (res.code === 200) {
      ElMessage.success(res.msg || "批量审核通过");
      loadList();
    } else {
      ElMessage.error(res.msg || "批量审核失败");
    }
  });
}

function handleBatchReject() {
  if (!selectedReviewIds.value.length) {
    ElMessage.warning("请先选择要驳回的审核任务");
    return;
  }
  openRejectDialog(
    `请输入批量驳回原因（共 ${selectedReviewIds.value.length} 项）`,
    reason => {
      rejectReviewBatch({
        reviewIdList: selectedReviewIds.value,
        reviewRemark: reason
      }).then(res => {
        if (res.code === 200) {
          ElMessage.success(res.msg || "批量驳回成功");
          loadList();
        } else {
          ElMessage.error(res.msg || "批量驳回失败");
        }
      });
    }
  );
}

function parseGallery(jsonText) {
  if (!jsonText) return [];
  try {
    const parsed = JSON.parse(jsonText);
    return Array.isArray(parsed) ? parsed.filter(Boolean) : [];
  } catch {
    return [];
  }
}

function handleOpenDetail(row) {
  getReviewDetail({ reviewId: row.reviewId }).then(res => {
    if (res.code !== 200 || !res.data) {
      ElMessage.error(res.msg || "获取审核详情失败");
      return;
    }
    detailData.value = res.data;
    const changes = res.data?.diff?.changes || {};
    diffRows.value = Object.keys(changes).map(key => ({
      field: key,
      before: changes[key]?.before == null ? "" : String(changes[key]?.before),
      after: changes[key]?.after == null ? "" : String(changes[key]?.after)
    }));
    previewData.value = res.data?.preview || {};
    previewGalleryList.value = parseGallery(previewData.value?.posterGalleryJson);
    detailVisible.value = true;
  });
}

onMounted(() => {
  initAuth();
  loadList();
  loadRejectReasons();
});
</script>
