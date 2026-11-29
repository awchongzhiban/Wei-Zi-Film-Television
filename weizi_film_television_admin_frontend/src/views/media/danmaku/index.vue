<template>
  <div class="danmaku-manage">
    <!-- 查询条件 -->
    <el-form :inline="true" :model="queryForm" class="query-form">
      <el-form-item label="内容ID">
        <el-input
          v-model="queryForm.contentId"
          clearable
          placeholder="内容ID"
          style="width: 120px"
        />
      </el-form-item>
      <el-form-item label="剧集ID">
        <el-input
          v-model="queryForm.episodeId"
          clearable
          placeholder="剧集ID（可选）"
          style="width: 130px"
        />
      </el-form-item>
      <el-form-item label="影片MD5">
        <el-input
          v-model="queryForm.movieMd5"
          clearable
          placeholder="老影片MD5"
          style="width: 200px"
        />
      </el-form-item>
      <el-form-item label="内容">
        <el-input
          v-model="queryForm.keyword"
          clearable
          placeholder="弹幕内容关键字"
          style="width: 160px"
        />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryForm.status" clearable style="width: 110px">
          <el-option label="正常" :value="0" />
          <el-option label="待审核" :value="1" />
          <el-option label="已屏蔽" :value="2" />
          <el-option label="已删除" :value="3" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="handleQuery">查询</el-button>
        <el-button @click="handleReset">重置</el-button>
      </el-form-item>
      <el-form-item class="fr">
        <el-button type="primary" @click="importVisible = true">
          <el-icon><Upload /></el-icon>&nbsp;导入弹幕
        </el-button>
        <el-button type="danger" :disabled="!multipleSelection.length" @click="handleBatchDelete">
          批量删除
        </el-button>
      </el-form-item>
    </el-form>

    <!-- 列表 -->
    <el-table
      v-loading="loading"
      :data="list"
      border
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="45" />
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column label="弹幕内容" min-width="240" show-overflow-tooltip>
        <template #default="scope">
          <span :style="{ color: colorOf(scope.row.color) }">
            {{ scope.row.content }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="时间点" width="100">
        <template #default="scope">
          {{ formatTime(scope.row.videoTime) }}
        </template>
      </el-table-column>
      <el-table-column label="模式" width="80">
        <template #default="scope">
          <el-tag size="small" :type="modeTagType(scope.row.mode)">
            {{ modeLabel(scope.row.mode) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="likeCount" label="点赞" width="80" />
      <el-table-column label="权重" width="80">
        <template #default="scope">
          <span :class="{ 'low-weight': scope.row.weight < 5 }">
            {{ scope.row.weight }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="scope">
          <el-tag size="small" :type="statusTagType(scope.row.status)">
            {{ statusLabel(scope.row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="来源" width="120">
        <template #default="scope">
          {{ sourceLabel(scope.row.source) }}
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="发送时间" width="170" />
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="scope">
          <el-button
            v-if="scope.row.status !== 2"
            link
            type="warning"
            @click="handleBlock([scope.row.id])"
            >屏蔽</el-button
          >
          <el-button
            v-else
            link
            type="success"
            @click="handleRestore([scope.row.id])"
            >恢复</el-button
          >
          <el-button link type="danger" @click="handleBatchDelete([scope.row.id])"
            >删除</el-button
          >
        </template>
      </el-table-column>
    </el-table>

    <!-- 分页 -->
    <el-pagination
      class="pagination"
      :current-page="queryForm.pageNum"
      :page-size="queryForm.pageSize"
      :total="total"
      :page-sizes="[20, 50, 100]"
      layout="total, sizes, prev, pager, next, jumper"
      @size-change="handleSizeChange"
      @current-change="handleCurrentChange"
    />

    <!-- 导入弹幕弹窗 -->
    <el-dialog v-model="importVisible" title="导入弹幕" width="520px">
      <el-form :model="importForm" label-width="90px">
        <el-form-item label="关联内容">
          <el-input
            v-model="importForm.contentId"
            placeholder="内容ID（新内容体系）"
            style="width: 180px; margin-right: 8px"
          />
          <el-input
            v-model="importForm.movieMd5"
            placeholder="或影片MD5（老影片）"
            style="width: 200px"
          />
        </el-form-item>
        <el-form-item label="剧集ID">
          <el-input
            v-model="importForm.episodeId"
            placeholder="剧集类内容填写，电影留空"
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item label="文件格式">
          <el-radio-group v-model="importForm.format">
            <el-radio value="AUTO">自动识别</el-radio>
            <el-radio value="XML">B站XML</el-radio>
            <el-radio value="JSON">B站JSON</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="选择文件">
          <el-upload
            ref="uploadRef"
            :auto-upload="false"
            :limit="1"
            accept=".xml,.json"
            :on-change="handleFileChange"
          >
            <el-button type="primary">选择文件</el-button>
            <template #tip>
              <div class="el-upload__tip">
                支持 B 站导出的 .xml / .json 弹幕文件，单次最多 20000 条
              </div>
            </template>
          </el-upload>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importVisible = false">取消</el-button>
        <el-button type="primary" :loading="importing" @click="submitImport">
          开始导入
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import { Upload } from "@element-plus/icons-vue";
import {
  getDanmakuList,
  blockDanmaku,
  restoreDanmaku,
  deleteDanmaku,
  importDanmaku
} from "@/api/danmaku";

defineOptions({
  name: "DanmakuManage"
});

const loading = ref(false);
const list = ref<any[]>([]);
const total = ref(0);
const multipleSelection = ref<any[]>([]);

const queryForm = reactive({
  contentId: "",
  episodeId: "",
  movieMd5: "",
  keyword: "",
  status: undefined as number | undefined,
  pageNum: 1,
  pageSize: 20
});

// ---------- 导入 ----------
const importVisible = ref(false);
const importing = ref(false);
const uploadRef = ref();
const importFile = ref<File | null>(null);
const importForm = reactive({
  contentId: "",
  episodeId: "",
  movieMd5: "",
  format: "AUTO"
});

function handleFileChange(file: any) {
  importFile.value = file.raw;
}

async function submitImport() {
  if (!importFile.value) {
    ElMessage.warning("请选择要导入的文件");
    return;
  }
  if (!importForm.contentId && !importForm.movieMd5) {
    ElMessage.warning("请填写内容ID或影片MD5");
    return;
  }
  importing.value = true;
  try {
    const fd = new FormData();
    fd.append("file", importFile.value);
    if (importForm.contentId) fd.append("contentId", importForm.contentId);
    if (importForm.episodeId) fd.append("episodeId", importForm.episodeId);
    if (importForm.movieMd5) fd.append("movieMd5", importForm.movieMd5);
    fd.append("format", importForm.format);
    const res: any = await importDanmaku(fd);
    if (res?.code === 200) {
      ElMessage.success(res.msg || "导入成功");
      importVisible.value = false;
      importFile.value = null;
      fetchList();
    } else {
      ElMessage.error(res?.msg || "导入失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "导入失败");
  } finally {
    importing.value = false;
  }
}

// ---------- 列表 ----------
async function fetchList() {
  loading.value = true;
  try {
    const params: any = {
      pageNum: queryForm.pageNum,
      pageSize: queryForm.pageSize
    };
    if (queryForm.contentId) params.contentId = Number(queryForm.contentId);
    if (queryForm.episodeId) params.episodeId = Number(queryForm.episodeId);
    if (queryForm.movieMd5) params.movieMd5 = queryForm.movieMd5;
    if (queryForm.keyword) params.keyword = queryForm.keyword;
    if (queryForm.status !== undefined) params.status = queryForm.status;
    const res: any = await getDanmakuList(params);
    if (res?.code === 200) {
      list.value = res.data?.list || [];
      total.value = res.data?.total || 0;
    }
  } catch (e) {
    ElMessage.error("加载失败");
  } finally {
    loading.value = false;
  }
}

function handleQuery() {
  queryForm.pageNum = 1;
  fetchList();
}

function handleReset() {
  queryForm.contentId = "";
  queryForm.episodeId = "";
  queryForm.movieMd5 = "";
  queryForm.keyword = "";
  queryForm.status = undefined;
  queryForm.pageNum = 1;
  fetchList();
}

function handleSizeChange(size: number) {
  queryForm.pageSize = size;
  fetchList();
}

function handleCurrentChange(page: number) {
  queryForm.pageNum = page;
  fetchList();
}

function handleSelectionChange(val: any[]) {
  multipleSelection.value = val;
}

async function handleBlock(ids: number[]) {
  try {
    const res: any = await blockDanmaku(ids);
    if (res?.code === 200) {
      ElMessage.success(res.msg || "已屏蔽");
      fetchList();
    } else {
      ElMessage.error(res?.msg || "操作失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "操作失败");
  }
}

async function handleRestore(ids: number[]) {
  try {
    const res: any = await restoreDanmaku(ids);
    if (res?.code === 200) {
      ElMessage.success(res.msg || "已恢复");
      fetchList();
    } else {
      ElMessage.error(res?.msg || "操作失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "操作失败");
  }
}

async function handleBatchDelete(ids?: number[]) {
  const target = ids || multipleSelection.value.map((i) => i.id);
  if (!target || target.length === 0) {
    ElMessage.warning("请选择要删除的弹幕");
    return;
  }
  try {
    await ElMessageBox.confirm(
      `确定删除选中的 ${target.length} 条弹幕吗？删除后将不再展示。`,
      "确认删除",
      { type: "warning" }
    );
  } catch {
    return;
  }
  try {
    const res: any = await deleteDanmaku(target);
    if (res?.code === 200) {
      ElMessage.success(res.msg || "已删除");
      fetchList();
    } else {
      ElMessage.error(res?.msg || "删除失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "删除失败");
  }
}

// ---------- 展示辅助 ----------
function formatTime(ms: number) {
  if (ms == null) return "-";
  const totalSec = Math.floor(ms / 1000);
  const m = Math.floor(totalSec / 60);
  const s = totalSec % 60;
  return `${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
}

function colorOf(color: number) {
  if (color == null) return "inherit";
  return "#" + (color >>> 0).toString(16).padStart(6, "0");
}

function modeLabel(mode: number) {
  return { 1: "滚动", 2: "底部", 3: "顶部", 4: "逆向", 5: "定位" }[mode] || "滚动";
}
function modeTagType(mode: number) {
  return mode === 1 ? "primary" : mode === 2 ? "success" : "warning";
}

function statusLabel(status: number) {
  return { 0: "正常", 1: "待审核", 2: "已屏蔽", 3: "已删除" }[status] || "正常";
}
function statusTagType(status: number) {
  return status === 0 ? "success" : status === 1 ? "warning" : "danger";
}

function sourceLabel(source: string) {
  return (
    {
      USER: "用户发送",
      BILIBILI_XML: "B站XML导入",
      BILIBILI_JSON: "B站JSON导入",
      ADMIN: "管理员添加"
    }[source] || source
  );
}

onMounted(() => {
  fetchList();
});
</script>

<style scoped lang="scss">
.danmaku-manage {
  padding: 16px;
}
.query-form {
  margin-bottom: 12px;
  :deep(.el-form-item) {
    margin-bottom: 10px;
  }
}
.fr {
  float: right;
  margin-right: 0;
}
.pagination {
  margin-top: 14px;
  justify-content: flex-end;
}
.low-weight {
  color: #e6a23c;
  font-weight: 600;
}
</style>
