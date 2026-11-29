<template>
  <div>
    <el-form :inline="true">
      <el-form-item>
        <input
          ref="fileInputRef"
          type="file"
          multiple
          style="display: none"
          @change="onPickFiles"
        />
        <input
          ref="folderInputRef"
          type="file"
          multiple
          style="display: none"
          @change="onPickFiles"
        />
        <el-button type="primary" native-type="button" @click="pickFiles">
          选择文件
        </el-button>
        <el-button type="success" native-type="button" @click="pickFolder">
          选择文件夹
        </el-button>
        <el-button type="warning" native-type="button" @click="clearAll">
          清空
        </el-button>
        <el-button type="primary" native-type="button" @click="startUpload">
          上传选中文件
        </el-button>
      </el-form-item>
    </el-form>

    <el-table :data="treeData" row-key="id" border default-expand-all>
      <el-table-column prop="name" label="名称" min-width="260" />
      <el-table-column label="类型" width="140">
        <template #default="scope">
          <el-select v-if="!scope.row.isFolder" v-model="scope.row.mediaType">
            <el-option label="视频" value="video" />
            <el-option label="字幕" value="subtitle" />
            <el-option label="未知" value="unknown" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="音轨匹配关键词" min-width="220">
        <template #default="scope">
          <el-input
            v-if="!scope.row.isFolder && scope.row.mediaType === 'video'"
            v-model="scope.row.audioTrackKeyword"
            placeholder="例如: zh / chi / mandarin"
            clearable
          />
        </template>
      </el-table-column>
      <el-table-column label="字幕语言" min-width="180">
        <template #default="scope">
          <el-select
            v-if="!scope.row.isFolder && scope.row.mediaType === 'subtitle'"
            v-model="scope.row.subtitleLanguageId"
            clearable
            filterable
            placeholder="选择语言"
            style="width: 100%"
          >
            <el-option
              v-for="lang in languageList"
              :key="lang.languageId"
              :label="lang.languageName"
              :value="lang.languageId"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="上传" width="90">
        <template #default="scope">
          <el-checkbox v-if="!scope.row.isFolder" v-model="scope.row.enabled" />
        </template>
      </el-table-column>
      <el-table-column label="状态" width="160">
        <template #default="scope">
          <el-tag v-if="!scope.row.isFolder">
            {{ getStatusLabel(scope.row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="进度" width="200">
        <template #default="scope">
          <el-progress
            v-if="!scope.row.isFolder"
            :percentage="scope.row.progress || 0"
            :indeterminate="scope.row.status === UploadStatus.VERIFYING"
            :status="
              scope.row.status === UploadStatus.FAILED ? 'exception' : undefined
            "
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140">
        <template #default="scope">
          <el-button
            v-if="!scope.row.isFolder"
            size="small"
            type="danger"
            @click="handleRemoveRow(scope.row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-divider content-position="left">上传成功列表</el-divider>
    <el-table :data="successList" border>
      <el-table-column label="类型" width="100">
        <template #default="scope">
          <el-tag size="small">
            {{ getMediaTypeLabel(scope.row.mediaType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="显示名称" min-width="280">
        <template #default="scope">
          <span>{{ getFriendlyName(scope.row) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="字幕语言" width="180">
        <template #default="scope">
          <el-select
            v-if="scope.row.mediaType === 'subtitle'"
            v-model="scope.row.subtitleLanguageId"
            clearable
            filterable
            placeholder="选择语言"
            @change="val => onSuccessLanguageChange(scope.row, val)"
          >
            <el-option
              v-for="lang in languageList"
              :key="lang.languageId"
              :label="lang.languageName"
              :value="lang.languageId"
            />
          </el-select>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="movieMd5" label="MD5" min-width="220" />
      <el-table-column label="操作" width="200">
        <template #default="scope">
          <el-button
            v-if="scope.row.mediaType === 'video'"
            size="small"
            type="primary"
            @click="playSuccessItem(scope.row)"
          >
            播放
          </el-button>
          <el-button
            size="small"
            type="danger"
            @click="removeSuccessItem(scope.row)"
          >
            移除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="playerVisible" title="视频预览" width="760px">
      <video
        v-if="playerUrl"
        :src="playerUrl"
        controls
        autoplay
        style="width: 100%"
      />
    </el-dialog>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import SparkMD5 from "spark-md5";
import {
  UploadStatus,
  UploadStatusLabel
} from "@/views/media/components/uploadStatus";
import { useNoticeStoreHook } from "@/store/modules/notice";
import {
  breakpointUpload,
  removeFile,
  verifyFileNameAndTypeAndGetFileId
} from "@/api/uploadFile";
import { getToken } from "@/utils/auth";
import { getLanguageList, getTrackList, updateTrack } from "@/api/mediaMeta";

const props = defineProps({
  contentId: {
    type: Number,
    default: undefined
  },
  beforeUpload: {
    type: Function,
    default: undefined
  }
});

const emit = defineEmits(["uploaded"]);

const fileInputRef = ref();
const folderInputRef = ref();
const treeData = ref([]);
const successList = ref([]);
const playerVisible = ref(false);
const playerUrl = ref("");
const languageList = ref([]);
let seed = 0;

function getQueueStorageKey(contentId = props.contentId) {
  if (!contentId) return "";
  return `movie-upload-queue-${contentId}`;
}

function getSuccessStorageKey(contentId = props.contentId) {
  if (!contentId) return "";
  return `movie-upload-success-${contentId}`;
}

function uid() {
  seed += 1;
  return `mup_${seed}`;
}

function pickFiles() {
  if (fileInputRef.value) fileInputRef.value.value = "";
  fileInputRef.value?.click();
}

function pickFolder() {
  if (folderInputRef.value) {
    folderInputRef.value.value = "";
    folderInputRef.value.setAttribute("webkitdirectory", "true");
    folderInputRef.value.setAttribute("directory", "true");
  }
  folderInputRef.value?.click();
}

function safeParse(json, defaultValue) {
  try {
    return JSON.parse(json);
  } catch {
    return defaultValue;
  }
}

function buildFileSignatureByMeta(name, size, lastModified) {
  return `${name}__${size || 0}__${lastModified || 0}`;
}

function getRowFileSignature(row) {
  if (!row.fileMeta) return "";
  return buildFileSignatureByMeta(
    row.fileMeta.name,
    row.fileMeta.size,
    row.fileMeta.lastModified
  );
}

function toPersistRow(row) {
  return {
    id: row.id,
    name: row.name,
    mediaType: row.mediaType,
    audioTrackKeyword: row.audioTrackKeyword,
    subtitleLanguageId: row.subtitleLanguageId,
    enabled: row.enabled,
    status: row.status,
    progress: row.progress,
    movieMd5: row.movieMd5,
    fileMeta: row.fileMeta
  };
}

function persistQueue() {
  const key = getQueueStorageKey();
  if (!key) return;
  const persistRows = treeData.value
    .filter(item => item.status !== UploadStatus.SUCCESS)
    .map(toPersistRow);
  localStorage.setItem(key, JSON.stringify(persistRows));
}

function persistSuccessList() {
  const key = getSuccessStorageKey();
  if (!key) return;
  localStorage.setItem(key, JSON.stringify(successList.value));
}

function restoreQueue() {
  const key = getQueueStorageKey();
  if (!key) {
    treeData.value = [];
    return;
  }
  const persisted = safeParse(localStorage.getItem(key) || "[]", []);
  treeData.value = persisted.map(item => ({
    ...item,
    audioTrackKeyword: item.audioTrackKeyword || "",
    subtitleLanguageId: item.subtitleLanguageId,
    isFolder: false,
    file: undefined,
    cancelled: false,
    status: UploadStatus.MISSING,
    progress: 0
  }));
}

function restoreSuccessList() {
  const key = getSuccessStorageKey();
  if (!key) {
    successList.value = [];
    return;
  }
  successList.value = safeParse(localStorage.getItem(key) || "[]", []);
}

watch(
  treeData,
  () => {
    persistQueue();
  },
  { deep: true }
);

watch(
  successList,
  () => {
    persistSuccessList();
  },
  { deep: true }
);

function clearAll() {
  treeData.value = [];
  const key = getQueueStorageKey();
  if (key) localStorage.removeItem(key);
}

function detectType(fileName) {
  const ext = (fileName.split(".").pop() || "").toLowerCase();
  if (["mp4", "mkv"].includes(ext)) return "video";
  if (["srt", "ass", "vtt"].includes(ext)) return "subtitle";
  return "unknown";
}

function getStatusLabel(status) {
  return UploadStatusLabel[status] || UploadStatusLabel[UploadStatus.PENDING];
}

const noticeStore = useNoticeStoreHook();

function syncUploadNotice(item, detail) {
  const query = new URLSearchParams();
  if (props.contentId) query.set("contentId", String(props.contentId));
  if (item.movieMd5) query.set("movieMd5", item.movieMd5);
  noticeStore.upsertUploadNotice({
    id: String(item.id),
    title: item.name,
    progress: item.progress || 0,
    statusText: UploadStatusLabel[item.status] || UploadStatusLabel.PENDING,
    detail,
    targetPath: "/media/upload-task",
    targetQuery: query.toString()
  });
}

function buildTree(files) {
  return files.map(file => ({
    id: uid(),
    name: file.webkitRelativePath || file.name,
    isFolder: false,
    file,
    fileMeta: {
      name: file.webkitRelativePath || file.name,
      size: file.size,
      lastModified: file.lastModified
    },
    mediaType: detectType(file.name),
    audioTrackKeyword: "",
    subtitleLanguageId: undefined,
    enabled: true,
    status: UploadStatus.PENDING,
    progress: 0,
    cancelled: false,
    movieMd5: undefined
  }));
}

function onPickFiles(e) {
  const files = Array.from(e.target.files || []);
  if (!files.length) return;

  const incomingRows = buildTree(files);
  const waitingMap = new Map();

  treeData.value.forEach(row => {
    const sign = getRowFileSignature(row);
    if (row.status === UploadStatus.MISSING && sign) {
      waitingMap.set(sign, row);
    }
  });

  incomingRows.forEach(row => {
    const sign = getRowFileSignature(row);
    const waiting = waitingMap.get(sign);
    if (waiting) {
      waiting.file = row.file;
      waiting.status = UploadStatus.PENDING;
      waiting.progress = 0;
      waitingMap.delete(sign);
    } else {
      treeData.value.push(row);
    }
  });

  e.target.value = "";
}

function markRowSuccess(item, fileName) {
  item.status = UploadStatus.SUCCESS;
  const exists = successList.value.some(it => it.movieMd5 === item.movieMd5);
  if (!exists) {
    successList.value.unshift({
      id: item.id,
      name: item.name,
      fileName,
      mediaType: item.mediaType,
      subtitleLanguageId: item.subtitleLanguageId,
      movieMd5: item.movieMd5,
      uploadedAt: new Date().toLocaleString()
    });
  }
  treeData.value = treeData.value.filter(row => row.id !== item.id);
}

function getMediaTypeLabel(mediaType) {
  if (mediaType === "video") return "视频";
  if (mediaType === "subtitle") return "字幕";
  return "未知";
}

function getFriendlyName(row) {
  const sourceName = row.fileName || row.name || "";
  const normalized = sourceName.split("/").pop() || sourceName;
  if (row.mediaType !== "subtitle") {
    return normalized;
  }
  const language = languageList.value.find(
    item => item.languageId === row.subtitleLanguageId
  );
  if (language?.languageName) {
    return `${normalized} (${language.languageName})`;
  }
  return normalized;
}

async function onSuccessLanguageChange(row, languageId) {
  if (!row?.movieMd5 || !props.contentId) {
    return;
  }
  const language = languageList.value.find(item => item.languageId === languageId);
  const listRes = await getTrackList({
    contentId: props.contentId,
    trackType: "SUBTITLE"
  });
  const trackList = listRes?.data || [];
  const targetTrack = trackList.find(item => item.movieMd5 === row.movieMd5);
  if (!targetTrack?.trackId) {
    return;
  }
  const updateRes = await updateTrack({
    trackId: targetTrack.trackId,
    languageId,
    languageCode: language?.languageCode,
    trackLabel: language?.languageName
  });
  if (updateRes?.code === 200) {
    ElMessage.success("字幕语言更新成功");
  } else {
    ElMessage.error(updateRes?.msg || "字幕语言更新失败");
  }
}

async function calculateMd5(file, onProgress) {
  const blockSize = 1024 * 1024 * 5;
  const spark = new SparkMD5.ArrayBuffer();
  const reader = new FileReader();
  let start = 0;
  let lastPercent = -1;
  while (start < file.size) {
    const end = Math.min(start + blockSize, file.size);
    const blob = file.slice(start, end);
    reader.readAsArrayBuffer(blob);
    await new Promise(resolve => {
      reader.onload = resolve;
    });
    spark.append(reader.result);
    start = end;
    const percent = Math.floor((start / file.size) * 100);
    if (percent !== lastPercent) {
      lastPercent = percent;
      if (onProgress) onProgress(percent);
    }
    // 每片让出主线程，避免大文件（如十几 GB）计算 MD5 时界面卡死
    await new Promise(resolve => setTimeout(resolve, 0));
  }
  return spark.end();
}

function getErrorMessage(error) {
  return (
    error?.response?.data?.msg ||
    error?.response?.data?.message ||
    error?.message ||
    "上传失败"
  );
}

async function uploadOne(item) {
  try {
    const file = item.file;
    if (!file) {
      item.status = UploadStatus.MISSING;
      syncUploadNotice(item, "文件不存在，请重新选择");
      return;
    }
    const fileName = file.name;
    const fileType = (fileName.split(".").pop() || "").toLowerCase();
    const shardSize = 1024 * 1024 * 5;
    const shardTotal = Math.ceil(file.size / shardSize);

    item.status = UploadStatus.HASHING;
    item.progress = 0;
    syncUploadNotice(item, "正在计算文件指纹");
    const md5 = await calculateMd5(file, p => {
      item.progress = p;
      syncUploadNotice(item, `正在计算文件指纹 ${p}%`);
    });
    item.movieMd5 = md5;

    item.status = UploadStatus.VERIFYING;
    syncUploadNotice(item, "正在校验文件信息");
    const verifyRes = await verifyFileNameAndTypeAndGetFileId({
      fileName,
      fileType,
      fileSize: file.size,
      movieMd5: md5,
      movieShardTotal: shardTotal,
      mediaType: "MOVIE",
      audioTrackKeyword:
        item.mediaType === "video" ? item.audioTrackKeyword || "" : undefined,
      subtitleLanguageId:
        item.mediaType === "subtitle" ? item.subtitleLanguageId : undefined
    });
    if (verifyRes.code !== 200 || !verifyRes.data) {
      item.status = UploadStatus.FAILED;
      syncUploadNotice(item, "校验失败");
      ElMessage.error(
        `文件[${fileName}]校验失败: ${verifyRes.msg || "未知错误"}`
      );
      return;
    }

    const { movieId, movieIndex, isExist, isUpload } = verifyRes.data;
    if (isExist && !isUpload) {
      item.progress = 100;
      markRowSuccess(item, fileName);
      syncUploadNotice(item, "文件已存在，跳过上传");
      emit("uploaded", { contentId: props.contentId, movieMd5: md5, fileName });
      return;
    }

    item.status = UploadStatus.UPLOADING;
    syncUploadNotice(item, "开始分片上传");
    for (let i = movieIndex; i < shardTotal; i++) {
      if (item.cancelled) {
        item.status = UploadStatus.CANCELED;
        syncUploadNotice(item, "上传已取消");
        return;
      }
      const start = i * shardSize;
      const shard = file.slice(start, Math.min((i + 1) * shardSize, file.size));
      const data = new FormData();
      data.append("movieId", String(movieId));
      data.append("movieFile", shard);
      data.append("shardIndex", String(i));
      data.append("movieMd5", md5);
      const uploadRes = await uploadChunkWithRetry(data, 3);
      if (!uploadRes.ok) {
        item.status = UploadStatus.FAILED;
        syncUploadNotice(item, "上传失败");
        ElMessage.error(`文件[${fileName}]上传失败: ${uploadRes.message}`);
        return;
      }
      item.progress = Math.floor(((i + 1) / shardTotal) * 100);
      syncUploadNotice(item, `上传中 ${item.progress}%`);
    }
    markRowSuccess(item, fileName);
    syncUploadNotice(item, "上传完成");
    emit("uploaded", { contentId: props.contentId, movieMd5: md5, fileName });
  } catch (error) {
    item.status = UploadStatus.FAILED;
    syncUploadNotice(item, "上传异常");
    ElMessage.error(`上传异常: ${getErrorMessage(error)}`);
  }
}

async function startUpload() {
  if (props.beforeUpload) {
    const ok = await props.beforeUpload();
    if (!ok) return;
  }
  const selected = treeData.value.filter(
    item =>
      !item.isFolder &&
      item.enabled &&
      item.status !== UploadStatus.SUCCESS
  );
  if (!selected.length) {
    ElMessage.warning("没有可上传的文件");
    return;
  }

  for (const item of selected) {
    if (item.status === UploadStatus.UPLOADING) {
      continue;
    }
    // eslint-disable-next-line no-await-in-loop
    await uploadOne(item);
  }
}

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function uploadChunkWithRetry(data, retryTimes = 3) {
  let lastRes;
  for (let attempt = 1; attempt <= retryTimes; attempt += 1) {
    const res = await breakpointUpload(data);
    lastRes = res;
    if (res.ok) return res;
    if (!res.retriable || attempt === retryTimes) return res;
    await sleep(300 * attempt);
  }
  return (
    lastRes || {
      ok: false,
      code: -3,
      message: "unknown upload error",
      retriable: true,
      reason: "UNKNOWN"
    }
  );
}

async function handleRemoveRow(row) {
  await ElMessageBox.confirm("确认删除该条上传记录吗？", "删除确认", {
    type: "warning"
  });

  row.cancelled = true;
  if (row.movieMd5) {
    const fd = new FormData();
    fd.append("movieMd5", row.movieMd5);
    await removeFile(fd);
  }
  noticeStore.removeUploadNotice(String(row.id));
  treeData.value = treeData.value.filter(item => item.id !== row.id);
  ElMessage.success("已移除");
}

async function removeSuccessItem(row) {
  await ElMessageBox.confirm(
    "确认从成功列表中移除该记录吗？此操作会同时删除服务器上的视频/字幕文件（含源文件与转码切片），不可恢复。",
    "删除确认",
    {
      type: "warning"
    }
  );
  if (row.movieMd5) {
    // 服务器文件可能已在调试阶段被清理（如 movie 表记录已删除），
    // 此处仅做 best-effort 删除，无论成败都从本地列表移除，避免 localStorage 残留导致无法清除。
    try {
      const fd = new FormData();
      fd.append("movieMd5", row.movieMd5);
      await removeFile(fd);
    } catch (e) {
      console.warn("服务器文件删除失败，仅移除本地记录:", e);
    }
  }
  successList.value = successList.value.filter(item => item.id !== row.id);
  ElMessage.success("已彻底移除");
}

async function playSuccessItem(row) {
  if (row.mediaType && row.mediaType !== "video") {
    ElMessage.info("字幕文件不支持视频播放预览");
    return;
  }
  const token = getToken()?.token || "";
  const url = `/api/admin/movie/get/movie/${token}/${row.movieMd5}/m3u8`;
  try {
    const resp = await fetch(url, { method: "GET" });
    if (!resp.ok) {
      ElMessage.warning("视频切片暂未生成完成，请稍后再试");
      return;
    }
    playerUrl.value = url;
    playerVisible.value = true;
  } catch {
    ElMessage.error("播放地址访问失败，请检查服务状态");
  }
}

function clearPreviewPlayer() {
  playerUrl.value = "";
}

watch(playerVisible, value => {
  if (!value) {
    clearPreviewPlayer();
  }
});

watch(
  () => props.contentId,
  () => {
    restoreQueue();
    restoreSuccessList();
  }
);

onMounted(async () => {
  await nextTick();
  const langRes = await getLanguageList({ enabled: true });
  languageList.value = langRes?.data || [];
  restoreQueue();
  restoreSuccessList();
});

onBeforeUnmount(() => {
  clearPreviewPlayer();
});
</script>
