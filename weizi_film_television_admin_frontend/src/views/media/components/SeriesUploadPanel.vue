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
        <el-button type="primary" native-type="button" @click="pickFiles"
          >选择文件</el-button
        >
        <el-button type="success" native-type="button" @click="pickFolder"
          >选择文件夹</el-button
        >
        <el-button type="warning" native-type="button" @click="clearAll"
          >清空</el-button
        >
        <el-button type="primary" native-type="button" @click="startUpload">
          上传选中文件
        </el-button>
      </el-form-item>
    </el-form>

    <el-table :data="fileRows" border>
      <el-table-column prop="name" label="文件" min-width="260" />
      <el-table-column label="类型" width="140">
        <template #default="scope">
          <el-select v-model="scope.row.mediaType">
            <el-option label="视频" value="video" />
            <el-option label="字幕" value="subtitle" />
            <el-option label="未知" value="unknown" />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="集号" width="120">
        <template #default="scope">
          <el-input-number
            v-if="scope.row.mediaType === 'video'"
            v-model="scope.row.episodeNo"
            :min="1"
          />
        </template>
      </el-table-column>
      <el-table-column label="字幕归属" width="140">
        <template #default="scope">
          <el-select
            v-if="scope.row.mediaType === 'subtitle'"
            v-model="scope.row.subtitleEpisodeNo"
            clearable
          >
            <el-option
              v-for="no in episodeNos"
              :key="no"
              :label="`第${no}集`"
              :value="no"
            />
          </el-select>
        </template>
      </el-table-column>
      <el-table-column label="音轨匹配关键词" min-width="200">
        <template #default="scope">
          <el-input
            v-if="scope.row.mediaType === 'video'"
            v-model="scope.row.audioTrackKeyword"
            placeholder="例如: zh / chi / mandarin"
            clearable
          />
        </template>
      </el-table-column>
      <el-table-column label="字幕语言" min-width="180">
        <template #default="scope">
          <el-select
            v-if="scope.row.mediaType === 'subtitle'"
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
          <el-checkbox v-model="scope.row.enabled" />
        </template>
      </el-table-column>
      <el-table-column label="状态" width="140">
        <template #default="scope">
          <el-tag>{{ getStatusLabel(scope.row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="进度" width="190">
        <template #default="scope">
          <el-progress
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
            size="small"
            type="danger"
            @click="handleRemoveRow(scope.row)"
            >删除</el-button
          >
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
            >播放</el-button
          >
          <el-button
            size="small"
            type="danger"
            @click="removeSuccessItem(scope.row)"
            >移除</el-button
          >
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

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from "vue";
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
  contentId: { type: Number, default: undefined },
  beforeUpload: { type: Function, default: undefined }
});

const emit = defineEmits(["uploaded"]);

type UploadRow = {
  id: number;
  file?: File;
  name: string;
  mediaType: "video" | "subtitle" | "unknown";
  episodeNo: number;
  subtitleEpisodeNo?: number;
  audioTrackKeyword?: string;
  subtitleLanguageId?: number;
  enabled: boolean;
  status: string;
  progress: number;
  cancelled: boolean;
  movieMd5?: string;
  fileMeta?: { name: string; size: number; lastModified: number };
};

type SuccessItem = {
  id: number;
  name: string;
  mediaType?: "video" | "subtitle" | "unknown";
  subtitleLanguageId?: number;
  movieMd5?: string;
  uploadedAt: string;
};

const fileInputRef = ref<HTMLInputElement>();
const folderInputRef = ref<HTMLInputElement>();
const fileRows = ref<UploadRow[]>([]);
const successList = ref<SuccessItem[]>([]);
const playerVisible = ref(false);
const playerUrl = ref("");
const noticeStore = useNoticeStoreHook();
const languageList = ref<any[]>([]);

function getQueueStorageKey(contentId = props.contentId): string {
  if (!contentId) return "";
  return `series-upload-queue-${contentId}`;
}

function getSuccessStorageKey(contentId = props.contentId): string {
  if (!contentId) return "";
  return `series-upload-success-${contentId}`;
}

function safeParse<T>(json: string, defaultValue: T): T {
  try {
    return JSON.parse(json) as T;
  } catch {
    return defaultValue;
  }
}

function detectType(fileName: string): UploadRow["mediaType"] {
  const ext = (fileName.split(".").pop() || "").toLowerCase();
  if (["mp4", "mkv"].includes(ext)) return "video";
  if (["srt", "ass", "vtt"].includes(ext)) return "subtitle";
  return "unknown";
}

function detectEpisodeNo(fileName: string): number {
  const m = fileName.match(/第\s*(\d+)\s*[集话]|[Ee](\d{1,3})/);
  return Number(m?.[1] || m?.[2] || 1);
}

function getStatusLabel(status: string): string {
  return (
    UploadStatusLabel[status as keyof typeof UploadStatusLabel] ||
    UploadStatusLabel.PENDING
  );
}

function buildFileSignature(
  name: string,
  size?: number,
  lastModified?: number
): string {
  return `${name}__${size || 0}__${lastModified || 0}`;
}

function getRowSignature(row: UploadRow): string {
  if (!row.fileMeta) return "";
  return buildFileSignature(
    row.fileMeta.name,
    row.fileMeta.size,
    row.fileMeta.lastModified
  );
}

function syncUploadNotice(row: UploadRow, detail?: string): void {
  const query = new URLSearchParams();
  if (props.contentId) query.set("contentId", String(props.contentId));
  if (row.movieMd5) query.set("movieMd5", row.movieMd5);
  noticeStore.upsertUploadNotice({
    id: `series_${row.id}`,
    title: row.name,
    progress: row.progress || 0,
    statusText:
      UploadStatusLabel[row.status as keyof typeof UploadStatusLabel] ||
      UploadStatusLabel.PENDING,
    detail,
    targetPath: "/media/upload-task",
    targetQuery: query.toString()
  });
}

function toPersistRow(row: UploadRow) {
  return {
    id: row.id,
    name: row.name,
    mediaType: row.mediaType,
    episodeNo: row.episodeNo,
    subtitleEpisodeNo: row.subtitleEpisodeNo,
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
  localStorage.setItem(
    key,
    JSON.stringify(
      fileRows.value
        .filter(r => r.status !== UploadStatus.SUCCESS)
        .map(toPersistRow)
    )
  );
}

function persistSuccessList() {
  const key = getSuccessStorageKey();
  if (!key) return;
  localStorage.setItem(key, JSON.stringify(successList.value));
}

function restoreQueue() {
  const key = getQueueStorageKey();
  if (!key) {
    fileRows.value = [];
    return;
  }
  const persisted = safeParse<any[]>(localStorage.getItem(key) || "[]", []);
  fileRows.value = persisted.map(item => ({
    ...item,
    file: undefined,
    audioTrackKeyword: item.audioTrackKeyword || "",
    subtitleLanguageId: item.subtitleLanguageId,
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
  successList.value = safeParse<SuccessItem[]>(
    localStorage.getItem(key) || "[]",
    []
  );
}

watch(fileRows, persistQueue, { deep: true });
watch(successList, persistSuccessList, { deep: true });

const episodeNos = computed<number[]>(() => {
  const list = fileRows.value
    .filter(i => i.mediaType === "video")
    .map(i => Number(i.episodeNo || 0))
    .filter(Boolean);
  return Array.from(new Set(list)).sort((a, b) => a - b);
});

function pickFiles() {
  if (fileInputRef.value) fileInputRef.value.value = "";
  fileInputRef.value?.click();
}

function pickFolder() {
  if (folderInputRef.value) folderInputRef.value.value = "";
  folderInputRef.value?.click();
}

function clearAll() {
  fileRows.value = [];
  const key = getQueueStorageKey();
  if (key) localStorage.removeItem(key);
}

function onPickFiles(e: Event) {
  const target = e.target as HTMLInputElement;
  const files = target.files ? Array.from(target.files) : [];
  const incomingRows: UploadRow[] = files.map((raw, idx) => {
    const file = raw as File;
    const name = (file as any).webkitRelativePath || file.name;
    return {
      id: Date.now() + idx,
      file,
      name,
      mediaType: detectType(file.name),
      episodeNo: detectEpisodeNo(file.name),
      subtitleEpisodeNo: undefined,
      audioTrackKeyword: "",
      subtitleLanguageId: undefined,
      enabled: true,
      status: UploadStatus.PENDING,
      progress: 0,
      cancelled: false,
      movieMd5: undefined,
      fileMeta: { name, size: file.size, lastModified: file.lastModified }
    };
  });

  const waitingMap = new Map<string, UploadRow>();
  fileRows.value.forEach(row => {
    const sign = getRowSignature(row);
    if (row.status === UploadStatus.MISSING && sign) waitingMap.set(sign, row);
  });

  incomingRows.forEach(row => {
    const waiting = waitingMap.get(getRowSignature(row));
    if (waiting) {
      waiting.file = row.file;
      waiting.status = UploadStatus.PENDING;
      waiting.progress = 0;
    } else {
      fileRows.value.push(row);
    }
  });

  target.value = "";
}

function getErrorMessage(error: any): string {
  return (
    error?.response?.data?.msg ||
    error?.response?.data?.message ||
    error?.message ||
    "上传失败"
  );
}

async function md5(file: File, onProgress?: (percent: number) => void): Promise<string> {
  const blockSize = 1024 * 1024 * 5;
  const spark = new SparkMD5.ArrayBuffer();
  const reader = new FileReader();
  let start = 0;
  let lastPercent = -1;
  while (start < file.size) {
    const end = Math.min(start + blockSize, file.size);
    reader.readAsArrayBuffer(file.slice(start, end));
    await new Promise(resolve => {
      reader.onload = resolve;
    });
    spark.append(reader.result as ArrayBuffer);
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

function markRowSuccess(row: UploadRow) {
  row.status = UploadStatus.SUCCESS;
  successList.value.unshift({
    id: row.id,
    name: row.name,
    mediaType: row.mediaType,
    subtitleLanguageId: row.subtitleLanguageId,
    movieMd5: row.movieMd5,
    uploadedAt: new Date().toLocaleString()
  });
  fileRows.value = fileRows.value.filter(item => item.id !== row.id);
}

function getMediaTypeLabel(mediaType?: string) {
  if (mediaType === "video") return "视频";
  if (mediaType === "subtitle") return "字幕";
  return "未知";
}

function getFriendlyName(row: SuccessItem) {
  const normalized = (row.name || "").split("/").pop() || row.name || "";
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

async function onSuccessLanguageChange(row: SuccessItem, languageId?: number) {
  if (!row?.movieMd5 || !props.contentId) {
    return;
  }
  const language = languageList.value.find(
    item => item.languageId === languageId
  );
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

function sleep(ms: number) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function uploadChunkWithRetry(data: FormData, retryTimes = 3) {
  let lastRes: any;
  for (let attempt = 1; attempt <= retryTimes; attempt += 1) {
    const res = await breakpointUpload(data);
    lastRes = res;
    if (res.ok) return res;
    if (!res.retriable || attempt === retryTimes) return res;
    await sleep(300 * attempt);
  }
  return lastRes;
}

async function uploadOne(row: UploadRow) {
  try {
    const file = row.file;
    if (!file) {
      row.status = UploadStatus.MISSING;
      syncUploadNotice(row, "文件不存在，请重新选择");
      return;
    }

    const fileName = file.name;
    const fileType = (fileName.split(".").pop() || "").toLowerCase();
    const shardSize = 1024 * 1024 * 5;
    const shardTotal = Math.ceil(file.size / shardSize);

    row.status = UploadStatus.HASHING;
    row.progress = 0;
    syncUploadNotice(row, "正在计算文件指纹");
    const hash = await md5(file, p => {
      row.progress = p;
      syncUploadNotice(row, `正在计算文件指纹 ${p}%`);
    });
    row.movieMd5 = hash;

    row.status = UploadStatus.VERIFYING;
    syncUploadNotice(row, "正在校验文件信息");
    const verifyAudioTrackKeyword =
      row.mediaType === "video" ? row.audioTrackKeyword || "" : undefined;
    const verifySubtitleLanguageId =
      row.mediaType === "subtitle" ? row.subtitleLanguageId : undefined;
    const verifyRes = await verifyFileNameAndTypeAndGetFileId({
      fileName,
      fileType,
      fileSize: file.size,
      movieMd5: hash,
      movieShardTotal: shardTotal,
      mediaType: "TV",
      audioTrackKeyword: verifyAudioTrackKeyword,
      subtitleLanguageId: verifySubtitleLanguageId
    });

    if (verifyRes.code !== 200 || !verifyRes.data) {
      row.status = UploadStatus.FAILED;
      syncUploadNotice(row, "校验失败");
      ElMessage.error(
        `文件[${fileName}]校验失败: ${verifyRes.msg || "未知错误"}`
      );
      return;
    }

    const { movieId, movieIndex } = verifyRes.data;
    row.status = UploadStatus.UPLOADING;
    syncUploadNotice(row, "开始分片上传");

    for (let i = movieIndex; i < shardTotal; i++) {
      if (row.cancelled) {
        row.status = UploadStatus.CANCELED;
        syncUploadNotice(row, "上传已取消");
        return;
      }
      const start = i * shardSize;
      const end = Math.min((i + 1) * shardSize, file.size);
      const data = new FormData();
      data.append("movieId", String(movieId));
      data.append("movieFile", file.slice(start, end));
      data.append("shardIndex", String(i));
      data.append("movieMd5", hash);

      const res = await uploadChunkWithRetry(data, 3);
      if (!res?.ok) {
        row.status = UploadStatus.FAILED;
        syncUploadNotice(row, "上传失败");
        ElMessage.error(
          `文件[${fileName}]上传失败: ${res?.message || "未知错误"}`
        );
        return;
      }

      row.progress = Math.floor(((i + 1) / shardTotal) * 100);
      syncUploadNotice(row, `上传中 ${row.progress}%`);
    }

    markRowSuccess(row);
    syncUploadNotice(row, "上传完成");
    emit("uploaded", {
      contentId: props.contentId,
      movieMd5: hash,
      fileName,
      episodeNo: row.episodeNo,
      subtitleEpisodeNo: row.subtitleEpisodeNo
    });
  } catch (error) {
    row.status = UploadStatus.FAILED;
    syncUploadNotice(row, "上传异常");
    ElMessage.error(`上传异常: ${getErrorMessage(error)}`);
  }
}

async function handleRemoveRow(row: UploadRow) {
  await ElMessageBox.confirm("确认删除该条上传记录吗？", "删除确认", {
    type: "warning"
  });
  row.cancelled = true;
  if (row.movieMd5) {
    const fd = new FormData();
    fd.append("movieMd5", row.movieMd5);
    await removeFile(fd);
  }
  noticeStore.removeUploadNotice(`series_${row.id}`);
  fileRows.value = fileRows.value.filter(item => item.id !== row.id);
  ElMessage.success("已移除");
}

async function removeSuccessItem(row: SuccessItem) {
  await ElMessageBox.confirm(
    "确认从成功列表中移除该记录吗？此操作会同时删除服务器上的视频/字幕文件（含源文件与转码切片），不可恢复。",
    "删除确认",
    {
      type: "warning"
    }
  );
  if (row.movieMd5) {
    try {
      const fd = new FormData();
      fd.append("movieMd5", row.movieMd5);
      const res = await removeFile(fd);
      if (res?.code !== 200) {
        ElMessage.error(res?.msg || "服务器删除失败，请重试");
        return;
      }
    } catch (e) {
      ElMessage.error("删除服务器文件失败，请稍后重试");
      return;
    }
  }
  successList.value = successList.value.filter(item => item.id !== row.id);
  ElMessage.success("已彻底移除");
}

async function playSuccessItem(row: SuccessItem) {
  if ((row as any).mediaType && (row as any).mediaType !== "video") {
    ElMessage.info("字幕文件不支持视频播放预览");
    return;
  }
  const token = getToken()?.token || "";
  // 暂用现有播放接口，后端未提供独立 /admin/series 路由时可正常播放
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

async function startUpload() {
  if (props.beforeUpload) {
    const ok = await (props.beforeUpload as () => Promise<boolean>)();
    if (!ok) return;
  }
  const targets = fileRows.value.filter(
    i =>
      i.enabled &&
      i.status !== UploadStatus.SUCCESS &&
      i.status !== UploadStatus.MISSING
  );
  if (!targets.length) {
    ElMessage.warning("没有可上传的文件");
    return;
  }
  for (const row of targets) {
    await uploadOne(row);
  }
  ElMessage.success("上传任务已完成");
}

onMounted(async () => {
  const langRes = await getLanguageList({ enabled: true });
  languageList.value = langRes?.data || [];
  restoreQueue();
  restoreSuccessList();
  nextTick(() => {
    if (folderInputRef.value) {
      folderInputRef.value.setAttribute("webkitdirectory", "");
      folderInputRef.value.setAttribute("directory", "");
    }
  });
});

watch(
  () => props.contentId,
  () => {
    restoreQueue();
    restoreSuccessList();
  }
);
</script>
