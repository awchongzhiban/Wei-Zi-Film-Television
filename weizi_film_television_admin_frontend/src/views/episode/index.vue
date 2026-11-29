<template>
  <div>
    <el-form :inline="true" :model="queryForm">
      <el-form-item label="内容ID">
        <el-input-number v-model="queryForm.contentId" :min="1" />
      </el-form-item>
      <el-form-item label="季ID">
        <el-input-number v-model="queryForm.seasonId" :min="1" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
        <el-button v-if="showSave" type="success" @click="handleAdd">
          新增剧集
        </el-button>
        <el-button
          v-if="showUpdate"
          type="info"
          :disabled="!episodeList.length"
          @click="handleAutoReorder"
        >
          一键按集号重排
        </el-button>
        <el-button
          v-if="showUpdate"
          type="warning"
          :disabled="!episodeList.length"
          @click="handleSaveSort"
        >
          保存排序
        </el-button>
        <el-button
          v-if="showSubmitReview"
          type="warning"
          :disabled="!canBatchSubmitReview()"
          @click="handleBatchSubmitReview"
        >
          批量提交审核
        </el-button>
      </el-form-item>
    </el-form>

    <el-alert
      title="支持拖拽集号左侧图标调整顺序，保存后生效"
      type="info"
      :closable="false"
      style="margin-bottom: 10px"
    />

    <el-table
      :data="episodeList"
      border
      row-key="episodeId"
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="52" />
      <el-table-column label="排序" width="78" align="center">
        <template #default>
          <span class="drag-handle" title="拖拽排序">☰</span>
        </template>
      </el-table-column>
      <el-table-column prop="episodeId" label="剧集ID" width="100" />
      <el-table-column prop="contentId" label="内容ID" width="90" />
      <el-table-column prop="seasonId" label="季ID" width="80" />
      <el-table-column prop="episodeNo" label="集号" width="80" />
      <el-table-column prop="sortOrder" label="排序值" width="90" />
      <el-table-column prop="episodeTitle" label="标题" min-width="180" />
      <el-table-column prop="publishStatus" label="发布状态" width="140" />
      <el-table-column prop="latestReviewStatus" label="审核状态" width="120" />
      <el-table-column prop="remark" label="备注" min-width="220" />
      <el-table-column label="操作" width="420" fixed="right">
        <template #default="scope">
          <el-button
            size="small"
            type="success"
            :disabled="!episodePlayableMap[scope.row.episodeId]?.playable"
            @click="handlePlay(scope.row)"
          >
            播放
          </el-button>
          <el-button
            v-if="showUpdate"
            size="small"
            type="primary"
            @click="handleEdit(scope.row)"
          >
            编辑
          </el-button>
          <el-button
            v-if="showSubmitReview"
            size="small"
            type="warning"
            :disabled="!canSubmitReview(scope.row)"
            @click="handleSubmitReview(scope.row)"
          >
            提交审核
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div style="margin-top: 12px; text-align: right">
      <el-pagination
        v-model:current-page="queryForm.pageNum"
        v-model:page-size="queryForm.pageSize"
        :total="total"
        layout="total, prev, pager, next"
        @current-change="loadList"
      />
    </div>

    <el-dialog
      v-model="formVisible"
      :title="isEdit ? '编辑剧集' : '新增剧集'"
      width="760px"
    >
      <el-form :model="form" label-width="120px">
        <el-form-item label="内容ID">
          <el-input-number
            v-model="form.contentId"
            :min="1"
            :disabled="isEdit"
          />
        </el-form-item>
        <el-form-item label="季ID">
          <el-input-number
            v-model="form.seasonId"
            :min="1"
            :disabled="isEdit"
          />
        </el-form-item>
        <el-form-item label="集号">
          <el-input-number v-model="form.episodeNo" :min="1" />
        </el-form-item>
        <el-form-item label="排序值">
          <el-input-number v-model="form.sortOrder" :min="1" />
        </el-form-item>
        <el-form-item label="标题">
          <el-input v-model="form.episodeTitle" />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.episodeDesc" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="时长(秒)">
          <el-input-number
            v-model="form.durationSeconds"
            :min="0"
            :max="40000"
          />
        </el-form-item>
        <el-form-item label="VIP专享">
          <el-switch v-model="form.isVipOnly" />
        </el-form-item>
        <el-form-item label="试看秒数">
          <el-input-number v-model="form.trialSeconds" :min="0" :max="1800" />
        </el-form-item>
        <el-form-item label="最高分辨率">
          <el-select v-model="form.maxSourceResolution">
            <el-option label="4K" value="4K" />
            <el-option label="1080P" value="1080P" />
            <el-option label="720P" value="720P" />
            <el-option label="480P" value="480P" />
            <el-option label="360P" value="360P" />
          </el-select>
        </el-form-item>
        <el-form-item label="视频 md5">
          <el-input
            v-model="form.uploadedMovieMd5ListText"
            type="textarea"
            :rows="2"
            placeholder="可填一个或多个 movieMd5，逗号或换行分隔；留空表示不绑定视频"
          />
        </el-form-item>
        <el-form-item label="备注">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="真实备注信息（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="formVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="playerVisible" title="剧集播放预览" width="1100px">
      <ReMediaTrackPlayer
        v-if="playerVisible"
        :content-id="playerContentId"
        :episode-id="playerEpisodeId"
      />
    </el-dialog>
  </div>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import Sortable from "sortablejs";
import {
  getEpisodeList,
  saveEpisode,
  sortEpisode,
  updateEpisode,
  getEpisodeDetail
} from "@/api/content";
import { submitReview, submitReviewBatch, remindReview } from "@/api/review";
import { hasAuth } from "@/router/utils";
import ReMediaTrackPlayer from "@/components/ReMediaTrackPlayer/index.vue";
import { getPlaybackOptions } from "@/api/mediaMeta";

const total = ref(0);
const episodeList = ref([]);
const formVisible = ref(false);
const isEdit = ref(false);
const playerVisible = ref(false);
const playerContentId = ref();
const playerEpisodeId = ref();

const showSave = ref(false);
const showUpdate = ref(false);
const showSubmitReview = ref(false);
let sortableRef = null;

const queryForm = ref({
  contentId: undefined,
  seasonId: undefined,
  publishStatus: undefined,
  pageNum: 1,
  pageSize: 10
});

const form = ref({
  episodeId: undefined,
  contentId: undefined,
  seasonId: undefined,
  episodeNo: 1,
  sortOrder: 1,
  episodeTitle: "",
  episodeDesc: "",
  durationSeconds: 0,
  isVipOnly: false,
  trialSeconds: 300,
  maxSourceResolution: "4K",
  remark: "",
  uploadedMovieMd5ListText: ""
});

const selectedEpisodeIds = ref([]);
const episodePlayableMap = ref({});

function initAuth() {
  showSave.value = hasAuth("admin:content:episode:save");
  showUpdate.value = hasAuth("admin:content:episode:update");
  showSubmitReview.value =
    hasAuth("admin:review:submit") ||
    hasAuth("admin:media:series:review:submit");
}

function resetSortable() {
  sortableRef?.destroy();
  sortableRef = null;
}

function initSortable() {
  resetSortable();
  const tbody = document.querySelector(".el-table__body-wrapper tbody");
  if (!tbody) return;
  sortableRef = Sortable.create(tbody, {
    animation: 150,
    handle: ".drag-handle",
    onEnd: ({ oldIndex, newIndex }) => {
      if (oldIndex === newIndex || oldIndex == null || newIndex == null) return;
      const arr = [...episodeList.value];
      const row = arr.splice(oldIndex, 1)[0];
      arr.splice(newIndex, 0, row);
      episodeList.value = arr.map((item, index) => ({
        ...item,
        sortOrder: index + 1
      }));
    }
  });
}

async function refreshEpisodePlayableState(rows) {
  const nextState = {};
  await Promise.all(
    (rows || []).map(async row => {
      try {
        const res = await getPlaybackOptions({
          contentId: row.contentId,
          episodeId: row.episodeId
        });
        nextState[row.episodeId] = res?.code === 200 && !!res?.data?.playable;
      } catch {
        nextState[row.episodeId] = false;
      }
    })
  );
  episodePlayableMap.value = nextState;
}

async function loadList() {
  const res = await getEpisodeList(queryForm.value);
  if (res.code === 200 && res.data) {
    episodeList.value = (res.data.list || []).map((item, index) => ({
      ...item,
      sortOrder: item.sortOrder || index + 1
    }));
    total.value = res.data.total || 0;
    await refreshEpisodePlayableState(episodeList.value);
    await nextTick();
    initSortable();
  }
}

function handleQuery() {
  queryForm.value.pageNum = 1;
  loadList();
}

function handleReset() {
  queryForm.value = {
    contentId: undefined,
    seasonId: undefined,
    publishStatus: undefined,
    pageNum: 1,
    pageSize: 10
  };
  loadList();
}

function handleAdd() {
  isEdit.value = false;
  form.value = {
    episodeId: undefined,
    contentId: queryForm.value.contentId,
    seasonId: queryForm.value.seasonId,
    episodeNo: 1,
    sortOrder: (episodeList.value?.length || 0) + 1,
    episodeTitle: "",
    episodeDesc: "",
    durationSeconds: 0,
    isVipOnly: false,
    trialSeconds: 300,
    maxSourceResolution: "4K",
    remark: ""
  };
  formVisible.value = true;
}

function parseMd5Text(text) {
  if (!text) return [];
  return String(text)
    .split(/[\n,，]+/)
    .map(s => s.trim())
    .filter(Boolean);
}

async function handleEdit(row) {
  const res = await getEpisodeDetail(row.episodeId);
  if (res.code === 200 && res.data) {
    isEdit.value = true;
    const md5List =
      res.data.uploadedMovieMd5List && res.data.uploadedMovieMd5List.length
        ? res.data.uploadedMovieMd5List
        : parseMd5Text(res.data.remark);
    form.value = {
      ...form.value,
      ...res.data,
      uploadedMovieMd5ListText: (md5List || []).join("\n"),
      sortOrder: res.data.sortOrder || row.sortOrder || row.episodeNo || 1
    };
    formVisible.value = true;
  }
}

function handleSubmit() {
  const md5List = (form.value.uploadedMovieMd5ListText || "")
    .split(/[\n,，]+/)
    .map(s => s.trim())
    .filter(Boolean);
  const payload = {
    ...form.value,
    uploadedMovieMd5List: md5List
  };
  delete payload.uploadedMovieMd5ListText;
  const request = isEdit.value
    ? updateEpisode(payload)
    : saveEpisode(payload);
  request.then(res => {
    if (res.code === 200) {
      ElMessage.success(res.msg || "保存成功");
      formVisible.value = false;
      loadList();
    } else {
      ElMessage.error(res.msg || "保存失败");
    }
  });
}

function handleSaveSort(showSuccess = true) {
  const payload = episodeList.value.map((item, index) => ({
    episodeId: item.episodeId,
    sortOrder: index + 1
  }));
  sortEpisode(payload).then(res => {
    if (res.code === 200) {
      if (showSuccess) {
        ElMessage.success(res.msg || "排序保存成功");
      }
      loadList();
    } else {
      ElMessage.error(res.msg || "排序保存失败");
    }
  });
}

function handleAutoReorder() {
  ElMessageBox.confirm(
    "将按集号升序重排并立即保存（未筛选季时会先按季分组），是否继续？",
    "重排确认",
    {
      confirmButtonText: "确定",
      cancelButtonText: "取消",
      type: "warning"
    }
  )
    .then(() => {
      const hasSeasonFilter =
        queryForm.value.seasonId !== undefined &&
        queryForm.value.seasonId !== null;
      const sorted = [...episodeList.value].sort((a, b) => {
        if (!hasSeasonFilter) {
          const aSeason = Number(a.seasonId || 0);
          const bSeason = Number(b.seasonId || 0);
          if (aSeason !== bSeason) return aSeason - bSeason;
        }
        const aNo = Number(a.episodeNo || 0);
        const bNo = Number(b.episodeNo || 0);
        if (aNo !== bNo) return aNo - bNo;
        return Number(a.episodeId || 0) - Number(b.episodeId || 0);
      });
      episodeList.value = sorted.map((item, index) => ({
        ...item,
        sortOrder: index + 1
      }));
      handleSaveSort(false);
      ElMessage.success("已按集号重排并提交保存");
    })
    .catch(() => undefined);
}

function handleSelectionChange(rows) {
  selectedEpisodeIds.value = (rows || []).map(item => item.episodeId);
}

function resolveReviewScope(row) {
  const publishStatus = row?.publishStatus;
  const latestReviewStatus = row?.latestReviewStatus;
  if (
    publishStatus === "ONLINE" ||
    publishStatus === "APPROVED" ||
    latestReviewStatus === "APPROVED"
  ) {
    return "DELTA";
  }
  return "FULL";
}

function canSubmitReview(row) {
  return !!episodePlayableMap.value[row?.episodeId]?.playable;
}

function canBatchSubmitReview() {
  return (
    selectedEpisodeIds.value.length > 0 &&
    selectedEpisodeIds.value.every(id => !!episodePlayableMap.value[id])
  );
}

function handleSubmitReview(row) {
  if (!canSubmitReview(row)) {
    ElMessage.warning("请先确保该剧集已绑定视频且切片完成后再提交审核");
    return;
  }
  submitReview({
    targetType: "EPISODE",
    targetId: row.episodeId,
    reviewScope: resolveReviewScope(row)
  }).then(res => {
    if (res.code === 200) {
      ElMessage.success(res.msg || "提交成功");
      loadList();
      return;
    }
    if (
      (res.code === 601 || res.code === 602) &&
      res.data?.canRemind &&
      res.data?.reviewId
    ) {
      const message =
        res.code === 602
          ? "当前剧集无变更，无需重复提交。是否发送催审提醒？"
          : "该剧集已在待审核中，是否发送催审提醒？";
      ElMessageBox.confirm(message, "催审提示", {
        confirmButtonText: "催审",
        cancelButtonText: "取消",
        type: "warning"
      })
        .then(() => remindReview({ reviewId: res.data.reviewId }))
        .then(remindRes => {
          if (remindRes?.code === 200) {
            ElMessage.success(remindRes.msg || "催审已发送");
          } else {
            ElMessage.error(remindRes?.msg || "催审失败");
          }
        })
        .catch(() => undefined);
      return;
    }
    ElMessage.error(res.msg || "提交失败");
  });
}

function buildBatchSubmitMsg(res) {
  return (
    res.msg ||
    `批量提交完成，成功${res.data?.successCount || 0}条，合并${res.data?.mergedCount || 0}条`
  );
}

function handleBatchSubmitReview() {
  if (!selectedEpisodeIds.value.length) {
    ElMessage.warning("请先选择剧集");
    return;
  }
  if (!canBatchSubmitReview()) {
    ElMessage.warning("所选剧集中存在未切片完成项，无法批量提交审核");
    return;
  }
  const selectedRows = episodeList.value.filter(item =>
    selectedEpisodeIds.value.includes(item.episodeId)
  );
  const reviewScope = selectedRows.every(
    item => resolveReviewScope(item) === "DELTA"
  )
    ? "DELTA"
    : "FULL";
  submitReviewBatch({
    targetType: "EPISODE",
    targetIdList: selectedEpisodeIds.value,
    reviewScope
  })
    .then(res => {
      if (res.code === 200) {
        ElMessage.success(buildBatchSubmitMsg(res));
        loadList();
      } else {
        ElMessage.error(res.msg || "批量提交失败");
      }
    })
    .catch(() => undefined);
}

function handlePlay(row) {
  const opt = episodePlayableMap.value[row?.episodeId];
  if (!opt?.playable) {
    ElMessage.warning(opt?.reason || "暂未可播放：请先绑定并转码视频");
    return;
  }
  playerContentId.value = row.contentId;
  playerEpisodeId.value = row.episodeId;
  playerVisible.value = true;
}

onMounted(() => {
  initAuth();
  loadList();
});

onUnmounted(() => {
  resetSortable();
});
</script>

<style scoped>
.drag-handle {
  cursor: move;
  user-select: none;
  color: #909399;
  font-size: 16px;
}
</style>
