<template>
  <div>
    <el-form :inline="true" :model="queryForm">
      <el-form-item label="标题">
        <el-input
          v-model="queryForm.title"
          clearable
          placeholder="电视剧标题"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
        <el-button v-if="showSave" type="success" @click="handleAdd"
          >新增电视剧</el-button
        >
      </el-form-item>
    </el-form>

    <el-table :data="list" border>
      <el-table-column prop="contentId" label="ID" width="80" />
      <el-table-column prop="title" label="剧集标题" min-width="220" />
      <el-table-column label="总集数" width="100">
        <template #default="scope">
          <span>{{ scope.row.expectedEpisodeCount ?? "-" }}</span>
        </template>
      </el-table-column>
      <el-table-column label="完结" width="90">
        <template #default="scope">
          <el-tag :type="scope.row.completed ? 'success' : 'info'">
            {{ scope.row.completed ? "已完结" : "连载中" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="字幕" width="130">
        <template #default="scope">
          <el-tag v-if="hasNoSubtitle(scope.row.contentId)" type="warning"
            >字幕暂未上传</el-tag
          >
          <el-tag v-else type="success">字幕已上传</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="publishStatus" label="发布状态" width="120" />
      <el-table-column prop="latestReviewStatus" label="审核状态" width="120" />
      <el-table-column label="备注" min-width="260">
        <template #default="scope">
          <span>{{ (scope.row.remark || "-").toString() }}</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="560" fixed="right">
        <template #default="scope">
          <el-tooltip :content="t('module.mediaOps.play')">
            <el-button
              circle
              size="small"
              type="success"
              :disabled="!playableMap[scope.row.contentId]"
              @click="handlePlay(scope.row)"
            >
              <el-icon><VideoPlay /></el-icon>
            </el-button>
          </el-tooltip>

          <el-tooltip
            v-if="showUpdate"
            :content="t('module.mediaOps.editUpload')"
          >
            <el-button
              circle
              size="small"
              type="primary"
              @click="handleEdit(scope.row)"
            >
              <el-icon><EditPen /></el-icon>
            </el-button>
          </el-tooltip>

          <el-tooltip
            v-if="showEpisode"
            :content="t('module.mediaOps.episodeManage')"
          >
            <el-button
              circle
              size="small"
              type="info"
              @click="goEpisode(scope.row)"
            >
              <el-icon><List /></el-icon>
            </el-button>
          </el-tooltip>

          <el-tooltip
            v-if="showSubmitReview"
            :content="getSubmitReviewTooltip(scope.row)"
          >
            <el-button
              circle
              size="small"
              type="warning"
              :disabled="!canSubmitReview(scope.row)"
              @click="handleSubmitReview(scope.row)"
            >
              <el-icon><Promotion /></el-icon>
            </el-button>
          </el-tooltip>

          <el-dropdown
            v-if="showDoubanFetch || showComparePreview || showCompareApply"
            trigger="click"
            @command="cmd => handleMoreAction(scope.row, cmd)"
          >
            <el-button circle size="small">
              <el-icon><MoreFilled /></el-icon>
            </el-button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item v-if="showDoubanFetch" command="douban">{{
                  t("module.mediaOps.doubanFetch")
                }}</el-dropdown-item>
                <el-dropdown-item v-if="showComparePreview" command="preview">{{
                  t("module.mediaOps.comparePreview")
                }}</el-dropdown-item>
                <el-dropdown-item v-if="showCompareApply" command="apply">{{
                  t("module.mediaOps.compareApply")
                }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>

          <el-tooltip v-if="showDelete" :content="t('module.mediaOps.delete')">
            <el-button
              circle
              size="small"
              type="danger"
              :loading="!!deletingMap[scope.row.contentId]"
              :disabled="!!deletingMap[scope.row.contentId]"
              @click="handleDelete(scope.row)"
            >
              <el-icon><Delete /></el-icon>
            </el-button>
          </el-tooltip>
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

    <el-dialog v-model="playerVisible" title="剧集播放预览" width="1100px">
      <ReMediaTrackPlayer v-if="playerVisible" :content-id="playerContentId" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from "vue";
import { useI18n } from "vue-i18n";
import {
  Delete,
  EditPen,
  List,
  MoreFilled,
  Promotion,
  VideoPlay
} from "@element-plus/icons-vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { useRouter } from "vue-router";
import { hasAuth } from "@/router/utils";
import { deleteContent, getContentList } from "@/api/content";
import { remindReview, submitReview } from "@/api/review";
import { getPlaybackOptions } from "@/api/mediaMeta";
import ReMediaTrackPlayer from "@/components/ReMediaTrackPlayer/index.vue";

const { t } = useI18n();

const router = useRouter();
const total = ref(0);
const list = ref<any[]>([]);
const playerVisible = ref(false);
const playerContentId = ref<number>();

const showSave = ref(false);
const showUpdate = ref(false);
const showEpisode = ref(false);
const showDelete = ref(false);
const showSubmitReview = ref(false);
const showDoubanFetch = ref(false);
const showComparePreview = ref(false);
const showCompareApply = ref(false);

const queryForm = ref({
  contentType: "SERIES",
  title: undefined,
  pageNum: 1,
  pageSize: 10
});

const playableMap = ref<Record<number, boolean>>({});
const noSubtitleMap = ref<Record<number, boolean>>({});
const deletingMap = ref<Record<number, boolean>>({});
const submitReviewReasonMap = ref<Record<number, string>>({});

function initAuth() {
  showSave.value =
    hasAuth("admin:media:series:manage:update") ||
    hasAuth("admin:content:save");
  showUpdate.value =
    hasAuth("admin:media:series:manage:update") ||
    hasAuth("admin:content:update");
  showEpisode.value =
    hasAuth("admin:content:episode:list") ||
    hasAuth("admin:media:series:manage:view");
  showDelete.value = hasAuth("admin:media:series:manage:delete");
  showSubmitReview.value =
    hasAuth("admin:review:submit") ||
    hasAuth("admin:media:series:review:submit");
  showDoubanFetch.value = hasAuth("admin:media:series:douban:fetch");
  showComparePreview.value = hasAuth("admin:media:series:compare:preview");
  showCompareApply.value = hasAuth("admin:media:series:compare:apply");
}

async function refreshPlayableState(rows: any[]) {
  const nextPlayable: Record<number, boolean> = {};
  const nextNoSubtitle: Record<number, boolean> = {};
  const nextSubmitReason: Record<number, string> = {};
  await Promise.all(
    (rows || []).map(async row => {
      try {
        const resp = await getPlaybackOptions({ contentId: row.contentId });
        const ok = resp?.code === 200;
        const playable = ok ? !!resp?.data?.playable : false;
        const movieMd5List = ok ? resp?.data?.movieMd5List || [] : [];
        nextPlayable[row.contentId] = playable;
        const subtitleTracks = ok ? resp?.data?.subtitleTracks || [] : [];
        nextNoSubtitle[row.contentId] = subtitleTracks.length === 0;
        if (!movieMd5List.length) {
          nextSubmitReason[row.contentId] = "未绑定视频文件";
        } else {
          nextSubmitReason[row.contentId] = playable
            ? ""
            : resp?.data?.reason || resp?.msg || "视频转码未完成";
        }
      } catch {
        nextPlayable[row.contentId] = false;
        nextNoSubtitle[row.contentId] =
          noSubtitleMap.value[row.contentId] !== false;
        nextSubmitReason[row.contentId] =
          "无法获取播放能力，请检查切片状态或权限";
      }
    })
  );
  playableMap.value = nextPlayable;
  noSubtitleMap.value = nextNoSubtitle;
  submitReviewReasonMap.value = nextSubmitReason;
}

function hasNoSubtitle(contentId: number) {
  return !!noSubtitleMap.value[contentId];
}

function loadList() {
  getContentList(queryForm.value).then(async res => {
    if (res.code === 200 && res.data) {
      list.value = res.data.list || [];
      total.value = res.data.total || 0;
      await refreshPlayableState(list.value);
    }
  });
}

function handleQuery() {
  queryForm.value.pageNum = 1;
  loadList();
}

function handleReset() {
  queryForm.value = {
    contentType: "SERIES",
    title: undefined,
    pageNum: 1,
    pageSize: 10
  };
  loadList();
}

function handleAdd() {
  router.push("/media/series/editor");
}

function handleEdit(row: any) {
  router.push({
    path: "/media/series/editor",
    query: { contentId: row.contentId }
  });
}

function handleDelete(row: any) {
  if (deletingMap.value[row.contentId]) {
    return;
  }
  ElMessageBox.confirm(
    `确定删除电视剧【${row.title}】吗？将同步删除绑定视频`,
    "删除确认",
    {
      confirmButtonText: "确定",
      cancelButtonText: "取消",
      type: "warning"
    }
  )
    .then(async () => {
      deletingMap.value = { ...deletingMap.value, [row.contentId]: true };
      try {
        const res = await deleteContent(row.contentId);
        if (res.code === 200) {
          ElMessage.success(res.msg || "删除成功");
          await loadList();
        } else {
          ElMessage.error(res.msg || "删除失败");
        }
      } catch (e: any) {
        ElMessage.error(e?.message || "删除请求失败，请稍后重试");
      } finally {
        const next = { ...deletingMap.value };
        delete next[row.contentId];
        deletingMap.value = next;
      }
    })
    .catch(() => undefined);
}

function goEpisode(row: any) {
  router.push({ path: "/episode/index", query: { contentId: row.contentId } });
}

function resolveReviewScope(row: any) {
  if (
    row?.publishStatus === "ONLINE" ||
    row?.publishStatus === "APPROVED" ||
    row?.latestReviewStatus === "APPROVED"
  ) {
    return "DELTA";
  }
  return "FULL";
}

function handleSubmitReview(row: any) {
  const reason = submitReviewReasonMap.value[row.contentId];
  if (reason) {
    ElMessage.warning(`暂不可提交审核：${reason}`);
    return;
  }
  submitReview({
    targetType: "CONTENT",
    targetId: row.contentId,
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
          ? "当前内容无变更，无需重复提交。是否发送催审提醒？"
          : "该内容已在待审核中，是否发送催审提醒？";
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

function handleDoubanFetch(row: any) {
  ElMessage.info(`预留: 调用Python服务抓取剧集[${row.contentId}]豆瓣数据`);
}

function handleComparePreview(row: any) {
  ElMessage.info(`预留: 显示剧集[${row.contentId}]抓取前后对比`);
}

function handleCompareApply(row: any) {
  ElMessage.info(`预留: 应用剧集[${row.contentId}]抓取数据填充`);
}

function handleMoreAction(row: any, command: string) {
  if (command === "douban") {
    handleDoubanFetch(row);
  } else if (command === "preview") {
    handleComparePreview(row);
  } else if (command === "apply") {
    handleCompareApply(row);
  }
}

function handlePlay(row: any) {
  if (!playableMap.value[row.contentId]) {
    ElMessage.warning("暂未可播放：未绑定视频或转码未完成");
    return;
  }
  playerContentId.value = row.contentId;
  playerVisible.value = true;
}

function canSubmitReview(row: any) {
  return !submitReviewReasonMap.value[row.contentId];
}

function getSubmitReviewTooltip(row: any) {
  const reason = submitReviewReasonMap.value[row.contentId];
  return reason ? `暂不可提交：${reason}` : t("module.mediaOps.submitReview");
}

onMounted(() => {
  initAuth();
  loadList();
});
</script>
