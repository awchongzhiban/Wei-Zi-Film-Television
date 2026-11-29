<template>
  <div>
    <el-form :inline="true">
      <el-form-item>
        <el-button type="primary" @click="loadData">刷新</el-button>
        <el-switch
          v-model="autoRefresh"
          active-text="WebSocket实时"
          inactive-text="仅手动"
        />
      </el-form-item>
      <el-form-item label="只看已完成">
        <el-switch v-model="onlyCompleted" @change="syncQuery" />
      </el-form-item>
      <el-form-item label="MovieMd5">
        <el-input
          v-model="movieMd5Keyword"
          clearable
          placeholder="支持包含匹配"
          @change="syncQuery"
        />
      </el-form-item>
    </el-form>

    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="我的转码任务" name="mine" />
      <el-tab-pane v-if="canViewAll" label="全部转码任务" name="all" />
    </el-tabs>

    <el-table :data="filteredData" border>
      <el-table-column prop="movieMd5" label="MovieMd5" min-width="220" />
      <el-table-column prop="objectName" label="文件名" min-width="220" />
      <el-table-column prop="adminId" label="上传人ID" width="100" />
      <el-table-column prop="status" label="状态" width="120" />
      <el-table-column prop="priority" label="优先级" width="120">
        <template #default="scope">
          <el-input-number
            v-model="scope.row.priority"
            :min="0"
            :max="999"
            :disabled="!canManage"
          />
        </template>
      </el-table-column>
      <el-table-column label="进度" width="180">
        <template #default="scope">
          <el-progress :percentage="Number(scope.row.progress || 0)" />
        </template>
      </el-table-column>
      <el-table-column label="实时进度" min-width="220">
        <template #default="scope">
          <div>
            <span v-if="scope.row.processedSeconds != null">
              已处理 {{ formatSeconds(scope.row.processedSeconds) }}
            </span>
            <span v-if="scope.row.totalSeconds != null">
              / 总时长 {{ formatSeconds(scope.row.totalSeconds) }}
            </span>
            <span v-if="scope.row.etaSeconds != null">
              ，预计剩余 {{ formatSeconds(scope.row.etaSeconds) }}
            </span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="message" label="信息" min-width="180" />
      <el-table-column label="操作" width="320" fixed="right">
        <template #default="scope">
          <el-button
            size="small"
            type="primary"
            :disabled="!canManage"
            @click="changePriority(scope.row, false)"
          >
            更新优先级
          </el-button>
          <el-button
            size="small"
            type="warning"
            :disabled="!canManage"
            @click="changePriority(scope.row, true)"
          >
            抢占执行
          </el-button>
          <el-button
            size="small"
            type="danger"
            :disabled="!canManage"
            @click="pauseTask(scope.row)"
          >
            暂停
          </el-button>
          <el-button
            size="small"
            :disabled="!canManage"
            @click="resumeTask(scope.row)"
          >
            恢复
          </el-button>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import { ElMessage } from "element-plus";
import { hasAuth } from "@/router/utils";
import { getToken } from "@/utils/auth";
import { useRoute, useRouter } from "vue-router";
import {
  getAllTranscodeTasks,
  getMyTranscodeTasks,
  pauseTranscodeTask,
  resumeTranscodeTask,
  type TranscodeTask,
  updateTranscodePriority
} from "@/api/transcode";

const route = useRoute();
const router = useRouter();
const activeTab = ref<"mine" | "all">("mine");
const autoRefresh = ref(true);
const tableData = ref<TranscodeTask[]>([]);
const onlyCompleted = ref(false);
const movieMd5Keyword = ref("");
let ws: WebSocket | null = null;
let reconnectTimer: ReturnType<typeof setTimeout> | undefined;

const canViewAll = computed(() => hasAuth("admin:transcode:all:list"));
const canManage = computed(() =>
  hasAuth([
    "admin:transcode:all:list",
    "admin:transcode:priority:update",
    "admin:transcode:pause",
    "admin:transcode:resume"
  ])
);

async function loadData() {
  if (activeTab.value === "all" && canViewAll.value) {
    const res = await getAllTranscodeTasks();
    tableData.value = res?.data || [];
    return;
  }
  const res = await getMyTranscodeTasks();
  tableData.value = res?.data || [];
}

function buildWsUrl() {
  const token = getToken()?.token;
  if (!token) return "";
  const protocol = window.location.protocol === "https:" ? "wss" : "ws";
  const scope = activeTab.value === "all" && canViewAll.value ? "all" : "mine";
  return `${protocol}://${window.location.host}/api/admin/transcode/ws?token=${encodeURIComponent(token)}&scope=${scope}`;
}

function applyProgressPatch(data: any) {
  if (!data?.movieMd5) return;
  const idx = tableData.value.findIndex(
    item => item.movieMd5 === data.movieMd5
  );
  if (idx === -1) {
    loadData();
    return;
  }
  tableData.value[idx] = {
    ...tableData.value[idx],
    status: data.status ?? tableData.value[idx].status,
    progress: Number(data.progress ?? tableData.value[idx].progress ?? 0),
    message: data.message ?? tableData.value[idx].message,
    processedSeconds:
      data.processedSeconds ?? tableData.value[idx].processedSeconds ?? null,
    totalSeconds:
      data.totalSeconds ?? tableData.value[idx].totalSeconds ?? null,
    etaSeconds: data.etaSeconds ?? tableData.value[idx].etaSeconds ?? null,
    updateTime: data.updateTime ?? Date.now()
  };
}

function connectWs() {
  closeWs(false);
  if (!autoRefresh.value) return;
  const wsUrl = buildWsUrl();
  if (!wsUrl) return;
  ws = new WebSocket(wsUrl);

  ws.onmessage = event => {
    try {
      const payload = JSON.parse(event.data || "{}");
      if (payload.type === "transcodeProgress") {
        applyProgressPatch(payload.data);
      }
    } catch {
      // ignore invalid message
    }
  };

  ws.onclose = () => {
    if (!autoRefresh.value) return;
    reconnectTimer = setTimeout(() => {
      connectWs();
    }, 2000);
  };
}

function closeWs(clearReconnect = true) {
  if (clearReconnect && reconnectTimer) {
    clearTimeout(reconnectTimer);
    reconnectTimer = undefined;
  }
  if (ws) {
    ws.close();
    ws = null;
  }
}

const filteredData = computed(() => {
  return tableData.value.filter(item => {
    if (onlyCompleted.value && !item.isPlayer) {
      return false;
    }
    if (movieMd5Keyword.value) {
      return item.movieMd5?.includes(movieMd5Keyword.value.trim());
    }
    return true;
  });
});

function syncQuery() {
  router.replace({
    path: route.path,
    query: {
      ...route.query,
      completed: onlyCompleted.value ? "1" : "0",
      movieMd5: movieMd5Keyword.value || undefined,
      tab: activeTab.value
    }
  });
}

function handleTabChange() {
  loadData();
  connectWs();
  syncQuery();
}

async function changePriority(row: TranscodeTask, preempt: boolean) {
  const res = await updateTranscodePriority(
    row.movieMd5,
    Number(row.priority || 0),
    preempt
  );
  if (res?.code === 200) {
    ElMessage.success(preempt ? "已请求抢占执行" : "优先级更新成功");
    await loadData();
  } else {
    ElMessage.error(res?.msg || "操作失败");
  }
}

async function pauseTask(row: TranscodeTask) {
  const res = await pauseTranscodeTask(row.movieMd5);
  if (res?.code === 200) {
    ElMessage.success("暂停成功");
    await loadData();
  } else {
    ElMessage.error(res?.msg || "暂停失败");
  }
}

async function resumeTask(row: TranscodeTask) {
  const res = await resumeTranscodeTask(row.movieMd5);
  if (res?.code === 200) {
    ElMessage.success("恢复成功");
    await loadData();
  } else {
    ElMessage.error(res?.msg || "恢复失败");
  }
}

watch(autoRefresh, val => {
  if (val) {
    connectWs();
  } else {
    closeWs();
  }
});

onMounted(async () => {
  const qTab = String(route.query.tab || "mine");
  if (qTab === "all" && canViewAll.value) {
    activeTab.value = "all";
  }
  onlyCompleted.value = String(route.query.completed || "0") === "1";
  movieMd5Keyword.value = String(route.query.movieMd5 || "");
  if (!canViewAll.value && activeTab.value === "all") {
    activeTab.value = "mine";
  }
  await loadData();
  connectWs();
});

onBeforeUnmount(() => {
  closeWs();
});

function formatSeconds(value?: number | null) {
  if (value == null || Number.isNaN(value)) {
    return "--";
  }
  const total = Math.max(0, Math.floor(value));
  const h = Math.floor(total / 3600);
  const m = Math.floor((total % 3600) / 60);
  const s = total % 60;
  if (h > 0) {
    return `${h}h ${m}m ${s}s`;
  }
  if (m > 0) {
    return `${m}m ${s}s`;
  }
  return `${s}s`;
}
</script>
