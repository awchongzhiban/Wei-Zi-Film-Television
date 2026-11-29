<template>
  <div class="rating-stars">
    <div class="stars-row">
      <span
        v-for="i in 10"
        :key="i"
        class="star"
        :class="{
          filled: i <= displayScore,
          readonly: readonly,
          dimmed: !readonly && hoverScore > 0 && i > hoverScore
        }"
        @mouseenter="onHover(i)"
        @mouseleave="onLeave"
        @click="onClick(i)"
        >★</span
      >
      <span class="score-text">
        <template v-if="displayScore > 0">{{ displayScore.toFixed(1) }}</template>
        <template v-else>暂未评分</template>
      </span>
      <span v-if="count > 0" class="count-text">{{ count }} 人评分</span>
      <el-button
        v-if="!readonly && myScore > 0"
        link
        type="danger"
        size="small"
        @click="handleCancel"
        >取消评分</el-button
      >
    </div>
    <div v-if="!readonly && !isLogin" class="login-tip">
      登录后即可评分
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from "vue";
import { ElMessage } from "element-plus";
import { useUserStore } from "@/stores/user";
import {
  submitRating,
  getMyRating,
  getRatingSummary,
  cancelRating
} from "@/api/rating";

const props = withDefaults(
  defineProps<{
    movieMd5: string;
    contentId?: number;
    episodeId?: number;
    /** 只读展示（不参与评分交互） */
    readonly?: boolean;
  }>(),
  { readonly: false }
);

const emit = defineEmits<{
  (e: "change", payload: { avgScore: number; count: number }): void;
}>();

const userStore = useUserStore();
const isLogin = computed(() => userStore.isLogin);

const myScore = ref(0);
const avgScore = ref(0);
const count = ref(0);
const hoverScore = ref(0);

/** 悬停时预览悬停分值，否则显示我的评分（无则显示平均分取整） */
const displayScore = computed(() => {
  if (hoverScore.value > 0) return hoverScore.value;
  if (myScore.value > 0) return myScore.value;
  return Math.round(avgScore.value);
});

function onHover(i: number) {
  if (props.readonly) return;
  hoverScore.value = i;
}

function onLeave() {
  hoverScore.value = 0;
}

async function onClick(i: number) {
  if (props.readonly) return;
  if (!isLogin.value) {
    ElMessage.warning("请先登录后再评分");
    return;
  }
  try {
    const res: any = await submitRating(
      props.movieMd5,
      i,
      props.contentId,
      props.episodeId
    );
    if (res?.data?.code === 200) {
      myScore.value = i;
      // 后端回传最新聚合结果，直接采用，避免额外请求
      const d = res.data.data || {};
      if (d.avgScore != null) avgScore.value = Number(d.avgScore);
      if (d.count != null) count.value = Number(d.count);
      ElMessage.success("评分成功");
      emit("change", { avgScore: avgScore.value, count: count.value });
    } else {
      ElMessage.error(res?.data?.msg || "评分失败");
    }
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : "评分失败");
  }
}

async function handleCancel() {
  try {
    const res: any = await cancelRating(props.movieMd5);
    if (res?.data?.code === 200) {
      myScore.value = 0;
      await loadSummary();
      ElMessage.success("已取消评分");
      emit("change", { avgScore: avgScore.value, count: count.value });
    } else {
      ElMessage.error(res?.data?.msg || "操作失败");
    }
  } catch {
    ElMessage.error("操作失败");
  }
}

async function loadSummary() {
  try {
    const res: any = await getRatingSummary(props.movieMd5);
    if (res?.data?.code === 200 && res.data.data) {
      avgScore.value = Number(res.data.data.avgScore) || 0;
      count.value = Number(res.data.data.count) || 0;
    }
  } catch {
    /* 忽略 */
  }
}

async function loadMy() {
  if (!isLogin.value) {
    myScore.value = 0;
    return;
  }
  try {
    const res: any = await getMyRating(props.movieMd5);
    if (res?.data?.code === 200 && res.data.data) {
      myScore.value = Number(res.data.data.score) || 0;
    } else {
      myScore.value = 0;
    }
  } catch {
    myScore.value = 0;
  }
}

async function load() {
  await loadSummary();
  await loadMy();
}

onMounted(load);
watch(() => props.movieMd5, load);
watch(isLogin, loadMy);
</script>

<style scoped lang="scss">
.rating-stars {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.stars-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}
.star {
  font-size: 22px;
  line-height: 1;
  color: rgba(255, 255, 255, 0.2);
  cursor: pointer;
  transition: color var(--wz-duration) var(--wz-ease),
    transform var(--wz-duration) var(--wz-ease);
  &:hover {
    transform: scale(1.15);
  }
  &.filled {
    color: #ffc107;
  }
  &.dimmed {
    color: rgba(255, 255, 255, 0.15);
  }
  &.readonly {
    cursor: default;
    &:hover {
      transform: none;
    }
  }
}
.score-text {
  font-size: 18px;
  font-weight: 700;
  color: #ffc107;
  margin-left: 4px;
}
.count-text {
  font-size: 13px;
  color: var(--wz-text-secondary);
}
.login-tip {
  font-size: 12px;
  color: var(--wz-text-placeholder);
}
</style>
