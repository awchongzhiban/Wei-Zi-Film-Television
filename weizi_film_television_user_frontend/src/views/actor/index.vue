<template>
  <div class="actor-page">
    <el-skeleton v-if="loading" :rows="8" animated />

    <template v-else-if="actor">
      <!-- 人物信息卡 -->
      <div class="actor-hero">
        <div class="avatar-wrap">
          <el-image
            v-if="actor.avatarUrl"
            :src="actor.avatarUrl"
            fit="cover"
            class="avatar"
          >
            <template #error>
              <div class="avatar-fallback">{{ nameInitial }}</div>
            </template>
          </el-image>
          <div v-else class="avatar-fallback">{{ nameInitial }}</div>
        </div>

        <div class="actor-info">
          <h1 class="name">{{ actor.name }}</h1>
          <div v-if="actor.nameEn" class="name-en">{{ actor.nameEn }}</div>

          <div class="meta-list">
            <span v-if="genderLabel" class="meta-item">
              <span class="meta-label">性别</span>{{ genderLabel }}
            </span>
            <span v-if="actor.birthday" class="meta-item">
              <span class="meta-label">生日</span>{{ actor.birthday }}
            </span>
            <span v-if="actor.birthplace" class="meta-item">
              <span class="meta-label">出生地</span>{{ actor.birthplace }}
            </span>
            <span v-if="actor.contentCount" class="meta-item">
              <span class="meta-label">作品</span>{{ actor.contentCount }} 部
            </span>
          </div>

          <p v-if="actor.biography" class="bio">{{ actor.biography }}</p>
          <p v-else class="bio empty">暂无简介</p>
        </div>
      </div>

      <!-- 作品 -->
      <section class="works-section">
        <div class="works-header">
          <h2 class="section-title">作品</h2>
          <el-radio-group v-model="roleFilter" size="small" @change="loadWorks">
            <el-radio-button label="">全部</el-radio-button>
            <el-radio-button label="DIRECTOR">导演</el-radio-button>
            <el-radio-button label="ACTOR">演员</el-radio-button>
            <el-radio-button label="WRITER">编剧</el-radio-button>
          </el-radio-group>
        </div>

        <div v-if="worksLoading" class="works-grid">
          <el-skeleton v-for="i in 6" :key="i" animated>
            <template #template>
              <div class="skeleton-card">
                <el-skeleton-item variant="image" class="skeleton-poster" />
                <el-skeleton-item variant="text" class="skeleton-title" />
              </div>
            </template>
          </el-skeleton>
        </div>

        <div v-else-if="works.length" class="works-grid">
          <div
            v-for="w in works"
            :key="`${w.contentId}_${w.roleType}`"
            class="work-card"
            @click="goToContent(w)"
          >
            <div class="poster-wrap">
              <el-image :src="w.mainPosterUrl" fit="cover" class="poster" lazy>
                <template #error>
                  <div class="poster-fallback">暂无海报</div>
                </template>
              </el-image>
              <span class="role-tag">{{ roleLabel(w.roleType) }}</span>
            </div>
            <div class="work-title" :title="w.title">{{ w.title }}</div>
            <div class="work-sub">
              <span v-if="w.releaseYear">{{ w.releaseYear }}</span>
              <span v-if="w.characterName" class="character">
                饰 {{ w.characterName }}
              </span>
            </div>
          </div>
        </div>

        <el-empty v-else description="暂无作品" />
      </section>
    </template>

    <el-empty v-else description="人物不存在" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from "vue";
import { useRoute, useRouter } from "vue-router";
import { getActorDetail, getActorWorks, type ActorInfo, type ActorWork } from "@/api/actor";

const route = useRoute();
const router = useRouter();

const actorId = computed(() => Number(route.params.actorId));
const actor = ref<ActorInfo | null>(null);
const loading = ref(false);
const works = ref<ActorWork[]>([]);
const worksLoading = ref(false);
const roleFilter = ref("");

const nameInitial = computed(() => (actor.value?.name || "?").slice(0, 1));

const genderLabel = computed(() => {
  switch (actor.value?.gender) {
    case "MALE":
      return "男";
    case "FEMALE":
      return "女";
    default:
      return "";
  }
});

async function loadActor() {
  if (!actorId.value) return;
  loading.value = true;
  try {
    const res: any = await getActorDetail(actorId.value);
    if (res?.data?.code === 200 && res.data.data) {
      actor.value = res.data.data;
      document.title = `${res.data.data.name} - 人物`;
    } else {
      actor.value = null;
    }
  } catch {
    actor.value = null;
  } finally {
    loading.value = false;
  }
}

async function loadWorks() {
  if (!actorId.value) return;
  worksLoading.value = true;
  try {
    const res: any = await getActorWorks(actorId.value, roleFilter.value || undefined);
    const list = res?.data?.data || [];
    works.value = Array.isArray(list) ? list : [];
  } catch {
    works.value = [];
  } finally {
    worksLoading.value = false;
  }
}

/** 跳转到作品详情：剧集走剧集详情，电影走影片详情 */
function goToContent(work: ActorWork) {
  if (work.contentType === "SERIES") {
    router.push(`/serial/${work.contentId}`);
  } else {
    // 电影详情页以 movieMd5 定位，这里没有 md5，退回剧集详情路由由后端按 contentId 处理
    router.push(`/serial/${work.contentId}`);
  }
}

function roleLabel(role?: string) {
  switch (role) {
    case "DIRECTOR":
      return "导演";
    case "ACTOR":
      return "演员";
    case "WRITER":
      return "编剧";
    case "PRODUCER":
      return "制片";
    default:
      return "参与";
  }
}

watch(actorId, () => {
  loadActor();
  loadWorks();
});

onMounted(() => {
  loadActor();
  loadWorks();
});
</script>

<style scoped lang="scss">
.actor-page {
  padding: 20px 24px 40px;
  max-width: 1200px;
  margin: 0 auto;
  min-height: 100%;
  box-sizing: border-box;
}

/* ====== 人物信息 ====== */
.actor-hero {
  display: flex;
  gap: 24px;
  background: linear-gradient(135deg, #1c1c2e 0%, #16162a 100%);
  border-radius: 14px;
  padding: 24px;
  margin-bottom: 20px;
  box-shadow: 0 8px 32px rgba(0, 0, 0, 0.35);
}
.avatar-wrap {
  flex: none;
}
.avatar {
  width: 150px;
  height: 150px;
  border-radius: 10px;
  background: #333;
}
.avatar-fallback {
  width: 150px;
  height: 150px;
  border-radius: 10px;
  background: linear-gradient(135deg, #2a2a40, #3a3a55);
  color: #fff;
  font-size: 56px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
}
.actor-info {
  flex: 1;
  min-width: 0;
  color: #fff;
}
.name {
  font-size: 26px;
  margin: 0;
  line-height: 1.3;
}
.name-en {
  margin-top: 4px;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.5);
}
.meta-list {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 14px;
}
.meta-item {
  font-size: 13px;
  color: rgba(255, 255, 255, 0.8);
  .meta-label {
    color: rgba(255, 255, 255, 0.45);
    margin-right: 6px;
  }
}
.bio {
  margin-top: 16px;
  line-height: 1.8;
  font-size: 14px;
  color: rgba(255, 255, 255, 0.68);
  white-space: pre-wrap;
  max-height: 190px;
  overflow-y: auto;
  &::-webkit-scrollbar {
    width: 4px;
  }
  &::-webkit-scrollbar-thumb {
    background: rgba(255, 255, 255, 0.2);
    border-radius: 2px;
  }
  &.empty {
    color: rgba(255, 255, 255, 0.3);
  }
}

/* ====== 作品 ====== */
.works-section {
  background: #1a1a2e;
  border-radius: 12px;
  padding: 20px 22px;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.25);
}
.works-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
  margin-bottom: 16px;
}
.section-title {
  font-size: 17px;
  color: #fff;
  margin: 0;
}
.works-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
  gap: 16px;
}
.work-card {
  cursor: pointer;
  transition: transform 0.2s;
  &:hover {
    transform: translateY(-4px);
  }
}
.poster-wrap {
  position: relative;
  width: 100%;
  aspect-ratio: 2 / 3;
  border-radius: 8px;
  overflow: hidden;
  background: #252540;
}
.poster {
  width: 100%;
  height: 100%;
}
.poster-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: rgba(255, 255, 255, 0.3);
  font-size: 12px;
}
.role-tag {
  position: absolute;
  top: 6px;
  left: 6px;
  padding: 1px 7px;
  border-radius: 4px;
  background: rgba(0, 0, 0, 0.65);
  color: #fff;
  font-size: 11px;
}
.work-title {
  margin-top: 8px;
  font-size: 13px;
  color: #fff;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.work-sub {
  margin-top: 2px;
  font-size: 11px;
  color: rgba(255, 255, 255, 0.45);
  display: flex;
  gap: 6px;
  .character {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}

/* ====== 骨架屏 ====== */
.skeleton-card {
  .skeleton-poster {
    width: 100%;
    aspect-ratio: 2 / 3;
    border-radius: 8px;
  }
  .skeleton-title {
    margin-top: 8px;
    height: 14px;
  }
}
</style>
