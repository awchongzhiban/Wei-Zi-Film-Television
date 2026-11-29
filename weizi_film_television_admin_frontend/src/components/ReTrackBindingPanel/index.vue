<template>
  <div>
    <el-alert
      title="字幕统一按上传字幕管理；若视频含文本字幕会自动提取为字幕文件。"
      type="info"
      :closable="false"
      style="margin-bottom: 12px"
    />

    <div style="display: flex; gap: 8px; margin-bottom: 10px; flex-wrap: wrap">
      <el-button type="primary" @click="openTrackDialog()">新增轨道</el-button>
      <el-button @click="openLanguageDialog">语言管理</el-button>
      <el-button @click="loadData">刷新</el-button>
    </div>

    <el-table :data="trackList" border>
      <el-table-column prop="trackType" label="类型" width="100" />
      <el-table-column prop="movieMd5" label="视频MD5" min-width="220" />
      <el-table-column prop="trackIndex" label="内置索引" width="90" />
      <el-table-column prop="languageName" label="语言" width="140" />
      <el-table-column prop="displayName" label="显示名称" min-width="160" />
      <el-table-column prop="originalName" label="原始名称" min-width="160" />
      <el-table-column prop="customName" label="自定义名称" min-width="160" />
      <el-table-column prop="isDefault" label="默认" width="80">
        <template #default="scope">
          <el-tag :type="scope.row.isDefault ? 'success' : 'info'">
            {{ scope.row.isDefault ? "是" : "否" }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="sort" label="排序" width="80" />
      <el-table-column prop="fileUrl" label="外挂地址" min-width="240" />
      <el-table-column label="操作" width="200" fixed="right">
        <template #default="scope">
          <el-button
            size="small"
            type="primary"
            @click="openTrackDialog(scope.row)"
          >
            编辑
          </el-button>
          <el-button
            size="small"
            type="danger"
            @click="handleDeleteTrack(scope.row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="trackDialogVisible"
      :title="trackForm.trackId ? '编辑轨道' : '新增轨道'"
      width="760px"
    >
      <el-form :model="trackForm" label-width="120px">
        <el-form-item label="轨道类型">
          <el-select v-model="trackForm.trackType" style="width: 180px">
            <el-option label="字幕" value="SUBTITLE" />
          </el-select>
        </el-form-item>
        <el-form-item label="视频MD5">
          <el-select
            v-model="trackForm.movieMd5"
            filterable
            allow-create
            default-first-option
            style="width: 100%"
          >
            <el-option
              v-for="item in movieMd5Options"
              :key="item"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="内置轨道索引">
          <el-input-number v-model="trackForm.trackIndex" :min="0" :max="64" />
        </el-form-item>
        <el-form-item label="语言">
          <el-select
            v-model="trackForm.languageId"
            clearable
            filterable
            style="width: 300px"
          >
            <el-option
              v-for="lang in languageList"
              :key="lang.languageId"
              :label="`${lang.languageName} (${lang.languageCode})`"
              :value="lang.languageId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="原始名称">
          <el-input
            v-model="trackForm.originalName"
            placeholder="内置轨道可自动写入，外挂可填源文件名称"
          />
        </el-form-item>
        <el-form-item label="自定义名称">
          <el-input
            v-model="trackForm.customName"
            placeholder="可为空；为空则展示原始名称"
          />
        </el-form-item>
        <el-form-item label="默认轨道">
          <el-switch v-model="trackForm.isDefault" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="trackForm.sort" :min="0" :max="999" />
        </el-form-item>
        <el-form-item
          v-if="trackForm.sourceType === 'EXTERNAL'"
          label="外挂地址"
        >
          <el-input
            v-model="trackForm.fileUrl"
            placeholder="字幕直链（建议vtt）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="trackDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="handleSubmitTrack">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="languageDialogVisible" title="语言管理" width="760px">
      <div style="margin-bottom: 10px">
        <el-button type="primary" @click="openLanguageForm()"
          >新增语言</el-button
        >
      </div>
      <el-table :data="languageList" border>
        <el-table-column prop="languageCode" label="编码" width="140" />
        <el-table-column prop="languageName" label="名称" width="160" />
        <el-table-column
          prop="languageNativeName"
          label="本地名"
          min-width="160"
        />
        <el-table-column prop="sort" label="排序" width="80" />
        <el-table-column prop="enabled" label="启用" width="80">
          <template #default="scope">
            <el-tag :type="scope.row.enabled ? 'success' : 'info'">
              {{ scope.row.enabled ? "是" : "否" }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="scope">
            <el-button
              size="small"
              type="primary"
              @click="openLanguageForm(scope.row)"
              >编辑</el-button
            >
            <el-button
              size="small"
              type="danger"
              @click="handleDeleteLanguage(scope.row)"
              >删除</el-button
            >
          </template>
        </el-table-column>
      </el-table>

      <el-dialog
        v-model="languageFormVisible"
        :title="languageForm.languageId ? '编辑语言' : '新增语言'"
        width="560px"
        append-to-body
      >
        <el-form :model="languageForm" label-width="100px">
          <el-form-item label="语言编码">
            <el-input
              v-model="languageForm.languageCode"
              placeholder="如 zh-CN"
            />
          </el-form-item>
          <el-form-item label="语言名称">
            <el-input
              v-model="languageForm.languageName"
              placeholder="如 中文（简体）"
            />
          </el-form-item>
          <el-form-item label="本地名">
            <el-input
              v-model="languageForm.languageNativeName"
              placeholder="如 简体中文"
            />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="languageForm.sort" :min="0" :max="999" />
          </el-form-item>
          <el-form-item label="启用">
            <el-switch v-model="languageForm.enabled" />
          </el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="languageFormVisible = false">取消</el-button>
          <el-button type="primary" @click="handleSubmitLanguage"
            >保存</el-button
          >
        </template>
      </el-dialog>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  deleteLanguage,
  deleteTrack,
  getLanguageList,
  getPlaybackOptions,
  getTrackList,
  saveLanguage,
  saveTrack,
  type ContentMediaTrack,
  type ContentMediaTrackPayload,
  type MediaLanguage,
  updateLanguage,
  updateTrack
} from "@/api/mediaMeta";

const props = defineProps<{
  contentId?: number;
  episodeId?: number;
}>();

const trackList = ref<ContentMediaTrack[]>([]);
const languageList = ref<MediaLanguage[]>([]);
const movieMd5Options = ref<string[]>([]);

const trackDialogVisible = ref(false);
const languageDialogVisible = ref(false);
const languageFormVisible = ref(false);

const trackForm = ref<ContentMediaTrackPayload>({
  trackId: undefined,
  contentId: undefined,
  episodeId: undefined,
  movieMd5: "",
  trackType: "SUBTITLE",
  sourceType: "EXTERNAL",
  trackIndex: 0,
  languageId: undefined,
  trackLabel: "",
  originalName: "",
  customName: "",
  isDefault: false,
  sort: 0,
  fileUrl: "",
  status: "ENABLED"
});

const languageForm = ref<Partial<MediaLanguage>>({
  languageId: undefined,
  languageCode: "",
  languageName: "",
  languageNativeName: "",
  sort: 0,
  enabled: true
});

const ownerReady = computed(() => !!props.contentId || !!props.episodeId);

async function loadData() {
  if (!ownerReady.value) return;
  const [trackRes, langRes, playbackRes] = await Promise.all([
    getTrackList({ contentId: props.contentId, episodeId: props.episodeId }),
    getLanguageList({ enabled: true }),
    getPlaybackOptions({
      contentId: props.contentId,
      episodeId: props.episodeId
    })
  ]);

  trackList.value = trackRes.data || [];
  languageList.value = langRes.data || [];
  movieMd5Options.value = playbackRes.data?.movieMd5List || [];
}

function resetTrackForm() {
  trackForm.value = {
    trackId: undefined,
    contentId: props.contentId,
    episodeId: props.episodeId,
    movieMd5: movieMd5Options.value[0] || "",
    trackType: "SUBTITLE",
    sourceType: "EXTERNAL",
    trackIndex: 0,
    languageId: undefined,
    trackLabel: "",
    originalName: "",
    customName: "",
    isDefault: false,
    sort: 0,
    fileUrl: "",
    status: "ENABLED"
  };
}

function openTrackDialog(row?: ContentMediaTrack) {
  if (!ownerReady.value) {
    ElMessage.warning("请先选择内容或剧集");
    return;
  }
  if (row) {
    trackForm.value = {
      ...row,
      trackType: "SUBTITLE",
      sourceType: "EXTERNAL",
      originalName: row.originalName || row.trackLabel || "",
      customName: row.customName || "",
      contentId: row.contentId ?? props.contentId,
      episodeId: row.episodeId ?? props.episodeId
    };
  } else {
    resetTrackForm();
  }
  trackDialogVisible.value = true;
}

async function handleSubmitTrack() {
  if (!trackForm.value.movieMd5) {
    ElMessage.warning("movieMd5不可为空");
    return;
  }
  if (!trackForm.value.trackType) {
    ElMessage.warning("轨道类型不可为空");
    return;
  }
  trackForm.value.trackType = "SUBTITLE";
  trackForm.value.sourceType = "EXTERNAL";
  trackForm.value.trackLabel =
    trackForm.value.customName || trackForm.value.originalName || "";

  const request = trackForm.value.trackId
    ? updateTrack(trackForm.value)
    : saveTrack(trackForm.value);
  const res = await request;
  if (res.code === 200) {
    ElMessage.success(res.msg || "保存成功");
    trackDialogVisible.value = false;
    await loadData();
  } else {
    ElMessage.error(res.msg || "保存失败");
  }
}

function handleDeleteTrack(row: ContentMediaTrack) {
  ElMessageBox.confirm(
    `确认删除轨道【${row.displayName || row.customName || row.originalName || row.trackLabel || row.trackId}】?`,
    "删除确认",
    {
      type: "warning"
    }
  )
    .then(async () => {
      const res = await deleteTrack(row.trackId);
      if (res.code === 200) {
        ElMessage.success(res.msg || "删除成功");
        await loadData();
      } else {
        ElMessage.error(res.msg || "删除失败");
      }
    })
    .catch(() => undefined);
}

function openLanguageDialog() {
  languageDialogVisible.value = true;
}

function openLanguageForm(row?: MediaLanguage) {
  languageForm.value = row
    ? { ...row }
    : {
        languageId: undefined,
        languageCode: "",
        languageName: "",
        languageNativeName: "",
        sort: 0,
        enabled: true
      };
  languageFormVisible.value = true;
}

async function handleSubmitLanguage() {
  if (!languageForm.value.languageCode || !languageForm.value.languageName) {
    ElMessage.warning("语言编码和名称不可为空");
    return;
  }
  const request = languageForm.value.languageId
    ? updateLanguage(languageForm.value)
    : saveLanguage(languageForm.value);
  const res = await request;
  if (res.code === 200) {
    ElMessage.success(res.msg || "保存成功");
    languageFormVisible.value = false;
    await loadData();
  } else {
    ElMessage.error(res.msg || "保存失败");
  }
}

function handleDeleteLanguage(row: MediaLanguage) {
  ElMessageBox.confirm(`确认删除语言【${row.languageName}】?`, "删除确认", {
    type: "warning"
  })
    .then(async () => {
      const res = await deleteLanguage(row.languageId);
      if (res.code === 200) {
        ElMessage.success(res.msg || "删除成功");
        await loadData();
      } else {
        ElMessage.error(res.msg || "删除失败");
      }
    })
    .catch(() => undefined);
}

watch(
  () => [props.contentId, props.episodeId],
  () => {
    loadData();
  }
);

onMounted(() => {
  loadData();
});
</script>
