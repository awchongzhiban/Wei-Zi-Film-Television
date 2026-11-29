<template>
  <div>
    <el-card>
      <template #header>
        <div
          style="
            display: flex;
            justify-content: space-between;
            align-items: center;
          "
        >
          <span>上传任务总览</span>
          <el-button link @click="clearDone">清理已完成/失败</el-button>
        </div>
      </template>

      <el-table :data="rows" border>
        <el-table-column prop="title" label="任务" min-width="260" />
        <el-table-column prop="description" label="描述" min-width="320" />
        <el-table-column prop="datetime" label="更新时间" width="180" />
        <el-table-column label="状态" width="140">
          <template #default="scope">
            <el-tag :type="scope.row.status || 'info'">
              {{ scope.row.extra || "-" }}
            </el-tag>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed } from "vue";
import { useRoute } from "vue-router";
import { useNoticeStoreHook } from "@/store/modules/notice";

const route = useRoute();
const noticeStore = useNoticeStoreHook();

const rows = computed(() => {
  const contentId = String(route.query.contentId || "").trim();
  const movieMd5 = String(route.query.movieMd5 || "").trim();
  return noticeStore.uploadNoticeList.filter(item => {
    const query = new URLSearchParams(item.targetQuery || "");
    const qContent = query.get("contentId") || "";
    const qMd5 = query.get("movieMd5") || "";
    if (contentId && qContent !== contentId) return false;
    return !(movieMd5 && qMd5 !== movieMd5);
  });
});

function clearDone() {
  const map = (noticeStore as any).uploadNoticeMap || {};
  (noticeStore as any).uploadNoticeMap = Object.fromEntries(Object.entries(map).filter(([, item]: any) => !/(完成|失败|取消)/.test(String(item?.extra || ""))));
}
</script>
