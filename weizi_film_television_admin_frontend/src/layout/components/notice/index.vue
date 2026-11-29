<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from "vue";
import NoticeList from "./noticeList.vue";
import Bell from "@iconify-icons/ep/bell";
import { ListItem, NoticeItemType, NoticeTabKey } from "./data";
import { useNoticeStoreHook } from "@/store/modules/notice";
import { useRouter } from "vue-router";

const router = useRouter();
const noticeStore = useNoticeStoreHook();
const notices = computed(() => noticeStore.tabs);
const noticesNum = computed(() => noticeStore.total);
const activeKey = ref<NoticeTabKey>(NoticeTabKey.ADMIN);

watch(
  notices,
  val => {
    if (!val.length) return;
    const hasCurrent = val.some(item => item.key === activeKey.value);
    if (!hasCurrent) {
      activeKey.value = val[0].key;
    }
  },
  { immediate: true }
);

function parseQuery(query?: string) {
  if (!query) return {};
  const s = query.startsWith("?") ? query.slice(1) : query;
  const params = new URLSearchParams(s);
  const result: Record<string, string> = {};
  params.forEach((value, key) => {
    result[key] = value;
  });
  return result;
}

async function handleItemClick(item: ListItem) {
  if (item.type === NoticeItemType.ADMIN && item.id) {
    await noticeStore.markAdminRead(item.id);
  }
  if (!item.targetPath) {
    return;
  }

  const query = parseQuery(item.targetQuery);
  const resolved = router.resolve({ path: item.targetPath, query });
  if (resolved.matched?.length) {
    router.push({ path: item.targetPath, query });
    return;
  }

  // Fallback to avoid dead-end 404 when backend sends an outdated path.
  router.push({
    path: "/media/movie/manage",
    query: query.movieMd5 ? { movieMd5: query.movieMd5 } : undefined
  });
}

async function markAllRead() {
  await noticeStore.markAllAdminRead();
}

onMounted(async () => {
  await noticeStore.loadAdminNotices(false, 80);
  noticeStore.connectAdminNoticeWs();
});

onBeforeUnmount(() => {
  noticeStore.disconnectAdminNoticeWs();
});
</script>

<template>
  <el-dropdown trigger="click" placement="bottom-end">
    <span class="dropdown-badge navbar-bg-hover select-none">
      <el-badge :value="noticesNum" :max="99" :hidden="noticesNum <= 0">
        <span class="header-notice-icon">
          <IconifyIconOffline :icon="Bell" />
        </span>
      </el-badge>
    </span>
    <template #dropdown>
      <el-dropdown-menu>
        <el-tabs
          v-model="activeKey"
          :stretch="true"
          class="dropdown-tabs"
          :style="{ width: notices.length === 0 ? '200px' : '360px' }"
        >
          <el-empty
            v-if="notices.length === 0"
            description="暂无消息"
            :image-size="60"
          />
          <span v-else>
            <template v-for="item in notices" :key="item.key">
              <el-tab-pane
                :label="`${item.name}(${item.list.length})`"
                :name="item.key"
              >
                <div
                  v-if="item.key === NoticeTabKey.ADMIN"
                  style="
                    display: flex;
                    justify-content: flex-end;
                    padding: 6px 12px 0;
                  "
                >
                  <el-button link size="small" @click="markAllRead">
                    全部已读
                  </el-button>
                </div>
                <el-scrollbar max-height="360px">
                  <div class="noticeList-container">
                    <NoticeList
                      :list="item.list"
                      @item-click="handleItemClick"
                    />
                  </div>
                </el-scrollbar>
              </el-tab-pane>
            </template>
          </span>
        </el-tabs>
      </el-dropdown-menu>
    </template>
  </el-dropdown>
</template>

<style lang="scss" scoped>
.dropdown-badge {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 48px;
  margin-right: 10px;
  cursor: pointer;

  .header-notice-icon {
    font-size: 18px;
  }
}

.dropdown-tabs {
  .noticeList-container {
    padding: 15px 24px 0;
  }

  :deep(.el-tabs__header) {
    margin: 0;
  }

  :deep(.el-tabs__nav-wrap)::after {
    height: 1px;
  }

  :deep(.el-tabs__nav-wrap) {
    padding: 0 24px;
  }
}
</style>
