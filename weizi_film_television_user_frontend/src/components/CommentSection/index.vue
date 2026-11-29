<template>
  <div class="comment-section">
    <!-- 发表框 -->
    <div class="send-box">
      <el-avatar :size="36" class="my-avatar">
        {{ myInitial }}
      </el-avatar>
      <div class="input-wrap">
        <el-input
          v-model="inputText"
          type="textarea"
          :rows="2"
          maxlength="1000"
          show-word-limit
          resize="none"
          :placeholder="isLogin ? '发一条友善的评论' : '登录后发表评论'"
          :disabled="!isLogin"
        />
        <div class="send-actions">
          <el-button
            v-if="!isLogin"
            type="primary"
            size="small"
            @click="goLogin"
            >登录</el-button
          >
          <el-button
            v-else
            type="primary"
            size="small"
            :loading="sending"
            :disabled="!inputText.trim()"
            @click="submitComment"
            >发表</el-button
          >
        </div>
      </div>
    </div>

    <!-- 评论列表 -->
    <div v-loading="loading" class="comment-list">
      <div v-for="c in list" :key="c.commentId" class="comment-item">
        <el-avatar :size="36" class="avatar">
          {{ (c.nickname || "U").charAt(0).toUpperCase() }}
        </el-avatar>
        <div class="comment-body">
          <div class="comment-head">
            <span class="nickname">{{ c.nickname || "匿名用户" }}</span>
            <span class="time">{{ formatTime(c.createTime) }}</span>
          </div>
          <div class="comment-content">{{ c.content }}</div>
          <div class="comment-actions">
            <button
              class="action-btn"
              :class="{ active: c.liked }"
              @click="toggleLike(c)"
            >
              👍 {{ c.likeCount || 0 }}
            </button>
            <button class="action-btn" @click="startReply(c)">回复</button>
            <button
              v-if="c.self"
              class="action-btn danger"
              @click="removeComment(c)"
            >
              删除
            </button>
            <button
              v-if="(c.replyCount || 0) > 0"
              class="action-btn"
              @click="toggleReplies(c)"
            >
              {{ expandedId === c.commentId ? "收起" : `查看 ${c.replyCount} 条回复` }}
            </button>
          </div>

          <!-- 回复输入框 -->
          <div v-if="replyTo === c.commentId" class="reply-box">
            <el-input
              v-model="replyText"
              type="textarea"
              :rows="2"
              maxlength="1000"
              resize="none"
              :placeholder="`回复 @${c.nickname}`"
            />
            <div class="reply-actions">
              <el-button size="small" @click="cancelReply">取消</el-button>
              <el-button
                type="primary"
                size="small"
                :loading="sending"
                :disabled="!replyText.trim()"
                @click="submitReply(c)"
                >回复</el-button
              >
            </div>
          </div>

          <!-- 回复列表（预览或展开） -->
          <div v-if="showReplies(c)" class="replies">
            <div
              v-for="r in displayReplies(c)"
              :key="r.commentId"
              class="reply-item"
            >
              <el-avatar :size="24" class="reply-avatar">
                {{ (r.nickname || "U").charAt(0).toUpperCase() }}
              </el-avatar>
              <div class="reply-body">
                <span class="reply-nick">{{ r.nickname || "匿名用户" }}：</span>
                <span class="reply-content">{{ r.content }}</span>
                <div class="reply-meta">
                  <span class="time">{{ formatTime(r.createTime) }}</span>
                  <button
                    class="action-btn sm"
                    :class="{ active: r.liked }"
                    @click="toggleLike(r)"
                  >
                    👍 {{ r.likeCount || 0 }}
                  </button>
                  <button
                    v-if="r.self"
                    class="action-btn sm danger"
                    @click="removeComment(r)"
                  >
                    删除
                  </button>
                </div>
              </div>
            </div>
            <div v-if="expandedId === c.commentId && hasMoreReplies(c)" class="more-replies">
              <el-button link type="primary" size="small" @click="loadMoreReplies(c)">
                加载更多回复
              </el-button>
            </div>
          </div>
        </div>
      </div>
    </div>

    <el-empty v-if="!loading && list.length === 0" description="还没有评论，来说两句吧" />

    <!-- 分页 -->
    <el-pagination
      v-if="total > pageSize"
      class="pagination"
      v-model:current-page="pageNum"
      :page-size="pageSize"
      :total="total"
      layout="prev, pager, next"
      @current-change="loadComments"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from "vue";
import { useRouter } from "vue-router";
import { ElMessage, ElMessageBox } from "element-plus";
import { useUserStore } from "@/stores/user";
import {
  sendComment as sendCommentApi,
  getCommentList,
  getCommentReplies,
  likeComment as likeCommentApi,
  deleteComment as deleteCommentApi,
  type CommentItem
} from "@/api/interaction";

const props = withDefaults(
  defineProps<{
    movieMd5: string;
    contentId?: number;
    episodeId?: number;
  }>(),
  {}
);

/** 评论总数变化时通知父组件（用于标题上的计数） */
const emit = defineEmits<{
  (e: "count-change", count: number): void;
}>();

const router = useRouter();
const userStore = useUserStore();
const isLogin = computed(() => userStore.isLogin);
const myInitial = computed(() =>
  (userStore.userInfo?.nickname || "U").charAt(0).toUpperCase()
);

const list = ref<CommentItem[]>([]);
const total = ref(0);
const loading = ref(false);
const sending = ref(false);
const pageNum = ref(1);
const pageSize = 20;

const inputText = ref("");
const replyText = ref("");
const replyTo = ref<number | null>(null);
/** 已展开全部回复的评论 ID */
const expandedId = ref<number | null>(null);
/** 展开后加载的完整回复，key 为父评论 ID */
const fullReplies = ref<Record<number, CommentItem[]>>({});

async function loadComments() {
  if (!props.movieMd5) return;
  loading.value = true;
  try {
    const res: any = await getCommentList({
      movieMd5: props.movieMd5,
      pageNum: pageNum.value,
      pageSize
    });
    if (res?.data?.code === 200 && res.data.data) {
      list.value = res.data.data.list || [];
      total.value = res.data.data.total || 0;
      emit("count-change", total.value);
    }
  } catch {
    /* 忽略 */
  } finally {
    loading.value = false;
  }
}

async function submitComment() {
  const text = inputText.value.trim();
  if (!text) return;
  sending.value = true;
  try {
    const res: any = await sendCommentApi({
      movieMd5: props.movieMd5,
      content: text,
      contentId: props.contentId,
      episodeId: props.episodeId
    });
    if (res?.data?.code === 200) {
      inputText.value = "";
      ElMessage.success("发表成功");
      await loadComments();
    } else {
      ElMessage.error(res?.data?.msg || "发表失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "发表失败");
  } finally {
    sending.value = false;
  }
}

function startReply(c: CommentItem) {
  if (!isLogin.value) {
    ElMessage.warning("请先登录");
    return;
  }
  replyTo.value = c.commentId;
  replyText.value = "";
}

function cancelReply() {
  replyTo.value = null;
  replyText.value = "";
}

async function submitReply(c: CommentItem) {
  const text = replyText.value.trim();
  if (!text) return;
  sending.value = true;
  try {
    const res: any = await sendCommentApi({
      movieMd5: props.movieMd5,
      content: text,
      parentId: c.commentId,
      contentId: props.contentId,
      episodeId: props.episodeId
    });
    if (res?.data?.code === 200) {
      replyText.value = "";
      replyTo.value = null;
      ElMessage.success("回复成功");
      // 展开该评论的回复，让用户立刻看到结果
      await loadFullReplies(c);
    } else {
      ElMessage.error(res?.data?.msg || "回复失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "回复失败");
  } finally {
    sending.value = false;
  }
}

async function toggleLike(c: CommentItem) {
  if (!isLogin.value) {
    ElMessage.warning("请先登录");
    return;
  }
  try {
    const res: any = await likeCommentApi(c.commentId);
    if (res?.data?.code === 200 && res.data.data) {
      c.liked = !!res.data.data.liked;
      c.likeCount = Number(res.data.data.likeCount) || 0;
    }
  } catch {
    ElMessage.error("操作失败");
  }
}

async function removeComment(c: CommentItem) {
  try {
    await ElMessageBox.confirm("确定删除这条评论吗？", "提示", {
      type: "warning"
    });
  } catch {
    return;
  }
  try {
    const res: any = await deleteCommentApi(c.commentId);
    if (res?.data?.code === 200) {
      ElMessage.success("已删除");
      await loadComments();
    } else {
      ElMessage.error(res?.data?.msg || "删除失败");
    }
  } catch {
    ElMessage.error("删除失败");
  }
}

/** 是否展示回复区：有预览回复，或已展开 */
function showReplies(c: CommentItem) {
  return expandedId.value === c.commentId || (c.replies && c.replies.length > 0);
}

/** 展开时用完整回复，否则用预览（最多2条） */
function displayReplies(c: CommentItem) {
  if (expandedId.value === c.commentId && fullReplies.value[c.commentId]) {
    return fullReplies.value[c.commentId];
  }
  return c.replies || [];
}

function hasMoreReplies(c: CommentItem) {
  const shown = displayReplies(c).length;
  return (c.replyCount || 0) > shown;
}

async function toggleReplies(c: CommentItem) {
  if (expandedId.value === c.commentId) {
    expandedId.value = null;
    return;
  }
  await loadFullReplies(c);
}

async function loadFullReplies(c: CommentItem) {
  try {
    const res: any = await getCommentReplies({
      parentId: c.commentId,
      pageNum: 1,
      pageSize: 50
    });
    if (res?.data?.code === 200 && res.data.data) {
      fullReplies.value[c.commentId] = res.data.data.list || [];
      expandedId.value = c.commentId;
    }
  } catch {
    /* 忽略 */
  }
}

async function loadMoreReplies(c: CommentItem) {
  const current = fullReplies.value[c.commentId]?.length || 0;
  if (current >= (c.replyCount || 0)) return;
  const nextPage = Math.floor(current / 20) + 1;
  try {
    const res: any = await getCommentReplies({
      parentId: c.commentId,
      pageNum: nextPage,
      pageSize: 20
    });
    if (res?.data?.code === 200 && res.data.data) {
      const more = res.data.data.list || [];
      // 去重追加，避免翻页边界重复
      const ids = new Set(
        (fullReplies.value[c.commentId] || []).map((r) => r.commentId)
      );
      fullReplies.value[c.commentId] = [
        ...(fullReplies.value[c.commentId] || []),
        ...more.filter((r: CommentItem) => !ids.has(r.commentId))
      ];
    }
  } catch {
    /* 忽略 */
  }
}

function goLogin() {
  router.push({ path: "/login", query: { redirect: router.currentRoute.value.fullPath } });
}

function formatTime(t: string) {
  if (!t) return "";
  const d = new Date(t.replace(/-/g, "/"));
  const now = new Date();
  const diff = now.getTime() - d.getTime();
  if (diff < 60 * 1000) return "刚刚";
  if (diff < 60 * 60 * 1000) return `${Math.floor(diff / 60000)} 分钟前`;
  if (diff < 24 * 60 * 60 * 1000) return `${Math.floor(diff / 3600000)} 小时前`;
  if (diff < 7 * 24 * 60 * 60 * 1000) return `${Math.floor(diff / 86400000)} 天前`;
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(
    d.getDate()
  ).padStart(2, "0")}`;
}

onMounted(loadComments);
watch(() => props.movieMd5, loadComments);
</script>

<style scoped lang="scss">
.comment-section {
  color: var(--wz-text-regular);
}

/* ====== 发表框 ====== */
.send-box {
  display: flex;
  gap: var(--wz-space);
  margin-bottom: var(--wz-space-lg);
}
.my-avatar {
  flex: none;
  background: var(--wz-brand);
  color: #fff;
  font-weight: 600;
}
.input-wrap {
  flex: 1;
}
.send-actions {
  display: flex;
  justify-content: flex-end;
  margin-top: var(--wz-space-sm);
}

/* ====== 评论列表 ====== */
.comment-list {
  min-height: 80px;
}
.comment-item {
  display: flex;
  gap: var(--wz-space);
  padding: var(--wz-space-md) 0;
  border-bottom: 1px solid var(--wz-border-light);
  &:last-child {
    border-bottom: none;
  }
}
.avatar {
  flex: none;
  background: var(--wz-bg-elevated);
  color: var(--wz-text-secondary);
  font-weight: 600;
}
.comment-body {
  flex: 1;
  min-width: 0;
}
.comment-head {
  display: flex;
  align-items: baseline;
  gap: var(--wz-space-sm);
}
.nickname {
  font-size: var(--wz-font);
  font-weight: 600;
  color: var(--wz-brand);
}
.time {
  font-size: var(--wz-font-xs);
  color: var(--wz-text-placeholder);
}
.comment-content {
  margin-top: 4px;
  font-size: var(--wz-font-md);
  line-height: 1.7;
  color: var(--wz-text-primary);
  white-space: pre-wrap;
  word-break: break-word;
}
.comment-actions {
  display: flex;
  gap: var(--wz-space-md);
  margin-top: 6px;
  flex-wrap: wrap;
}
.action-btn {
  padding: 0;
  border: none;
  background: transparent;
  color: var(--wz-text-secondary);
  font-size: var(--wz-font-sm);
  cursor: pointer;
  transition: color var(--wz-duration) var(--wz-ease);
  &:hover {
    color: var(--wz-brand);
  }
  &.active {
    color: var(--wz-brand);
    font-weight: 600;
  }
  &.danger:hover {
    color: var(--wz-danger);
  }
  &.sm {
    font-size: var(--wz-font-xs);
  }
}

/* ====== 回复 ====== */
.reply-box {
  margin-top: var(--wz-space-sm);
}
.reply-actions {
  display: flex;
  justify-content: flex-end;
  gap: var(--wz-space-sm);
  margin-top: 6px;
}
.replies {
  margin-top: var(--wz-space-sm);
  padding: var(--wz-space-sm) var(--wz-space);
  background: var(--wz-bg-hover);
  border-radius: var(--wz-radius);
}
.reply-item {
  display: flex;
  gap: var(--wz-space-sm);
  padding: 6px 0;
}
.reply-avatar {
  flex: none;
  background: var(--wz-bg-elevated);
  color: var(--wz-text-secondary);
  font-size: var(--wz-font-xs);
}
.reply-body {
  flex: 1;
  min-width: 0;
  font-size: var(--wz-font);
  line-height: 1.6;
}
.reply-nick {
  color: var(--wz-brand);
  font-weight: 600;
}
.reply-content {
  color: var(--wz-text-regular);
  word-break: break-word;
}
.reply-meta {
  display: flex;
  align-items: center;
  gap: var(--wz-space);
  margin-top: 2px;
}
.more-replies {
  margin-top: 4px;
}

.pagination {
  margin-top: var(--wz-space-lg);
  justify-content: center;
}
</style>
