<template>
  <div>
    <el-page-header :content="pageTitle" @back="goBack" />

    <el-card style="margin-top: 12px">
      <el-form
        ref="formRef"
        :model="form"
        :rules="formRules"
        label-width="120px"
      >
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" />
        </el-form-item>
        <el-form-item label="原始标题">
          <el-input v-model="form.originalTitle" />
        </el-form-item>
        <el-form-item v-if="isMovie" label="上映年份">
          <el-input-number v-model="form.releaseYear" :min="1900" :max="2100" />
        </el-form-item>
        <el-form-item label="预定上架时间">
          <el-date-picker
            v-model="form.expectedOnlineTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="选择预定上架时间"
          />
        </el-form-item>
        <el-form-item label="简介">
          <el-input v-model="form.description" type="textarea" :rows="4" />
        </el-form-item>

        <el-form-item label="素材上传">
          <input
            ref="mainPosterInputRef"
            type="file"
            accept="image/*"
            style="display: none"
            @change="handleMainPosterPick"
          />
          <input
            ref="mixedAssetInputRef"
            type="file"
            accept="image/*,video/*"
            multiple
            style="display: none"
            @change="handleMixedAssetPick"
          />

          <el-button type="primary" plain @click="pickMainPosterFile"
            >上传主海报</el-button
          >
          <el-button type="warning" plain @click="pickMixedAssetFile"
            >上传预告/图集</el-button
          >
          <el-button
            v-if="form.mainPosterUrl"
            type="danger"
            link
            @click="removeMainPoster"
          >
            移除主海报
          </el-button>
          <el-button
            v-if="form.trailerUrl"
            type="danger"
            link
            @click="removeTrailer"
          >
            移除预告片
          </el-button>

          <div
            style="
              display: flex;
              gap: 16px;
              flex-wrap: wrap;
              width: 100%;
              margin-top: 10px;
            "
          >
            <div>
              <div style="font-weight: 600">主海报</div>
              <el-image
                v-if="form.mainPosterUrl"
                :src="form.mainPosterUrl"
                fit="cover"
                style="width: 150px; height: 220px"
              />
              <el-empty v-else :image-size="56" description="未上传" />
            </div>
            <div style="flex: 1; min-width: 260px">
              <div style="font-weight: 600">预告/图集</div>
              <el-link
                v-if="form.trailerUrl"
                :href="form.trailerUrl"
                target="_blank"
                type="primary"
              >
                预告片
              </el-link>
              <div
                style="
                  display: flex;
                  gap: 10px;
                  flex-wrap: wrap;
                  margin-top: 8px;
                "
              >
                <div
                  v-for="(url, idx) in galleryAssetList"
                  :key="`${url}_${idx}`"
                  style="position: relative"
                >
                  <el-image
                    :src="url"
                    fit="cover"
                    style="width: 110px; height: 68px"
                  />
                  <el-button
                    size="small"
                    type="danger"
                    circle
                    style="position: absolute; top: 4px; right: 4px"
                    @click="removeGalleryAsset(url)"
                  >
                    ×
                  </el-button>
                </div>
              </div>
            </div>
          </div>
        </el-form-item>

        <el-form-item label="VIP">
          <el-switch v-model="form.isVipOnly" />
        </el-form-item>
        <el-form-item label="试看秒数">
          <el-input-number v-model="form.trialSeconds" :min="0" :max="1800" />
        </el-form-item>
        <el-form-item v-if="isSeries" label="总集数">
          <el-input-number
            v-model="form.expectedEpisodeCount"
            :min="0"
            :max="100000"
          />
        </el-form-item>
        <el-form-item v-if="isSeries" label="是否完结">
          <el-switch
            v-model="form.completed"
            active-text="已完结"
            inactive-text="连载中"
          />
        </el-form-item>
        <el-form-item label="最高分辨率">
          <el-select v-model="form.maxSourceResolution">
            <el-option label="4K" value="4K" />
            <el-option label="1080P" value="1080P" />
            <el-option label="720P" value="720P" />
            <el-option label="480P" value="480P" />
            <el-option label="360P" value="360P" />
          </el-select>
        </el-form-item>
      </el-form>

      <div style="margin-top: 12px">
        <el-button @click="goBack">取消</el-button>
        <el-button type="primary" @click="handleSaveClick"
          >保存基础信息</el-button
        >
      </div>
    </el-card>

    <!-- 演职员：内容保存后（有 contentId）才可关联 -->
    <el-card v-if="form.contentId" style="margin-top: 12px">
      <template #header>
        <div
          style="display: flex; align-items: center; justify-content: space-between"
        >
          <span>演职员</span>
          <el-button type="primary" size="small" @click="openActorPicker"
            >添加人员</el-button
          >
        </div>
      </template>
      <el-table
        :data="actorList"
        border
        stripe
        size="small"
        v-loading="actorLoading"
      >
        <el-table-column label="头像" width="64">
          <template #default="{ row }">
            <el-avatar v-if="row.avatarUrl" :src="row.avatarUrl" :size="36" />
            <el-avatar v-else :size="36">{{
              (row.actorName || "?").slice(0, 1)
            }}</el-avatar>
          </template>
        </el-table-column>
        <el-table-column prop="actorName" label="姓名" min-width="110" />
        <el-table-column label="身份" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="roleTagType(row.roleType)">{{
              roleLabel(row.roleType)
            }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="饰演" min-width="120">
          <template #default="{ row }">
            <span v-if="row.roleType === 'ACTOR'">{{
              row.characterName || "-"
            }}</span>
            <span v-else style="color: #c0c4cc">-</span>
          </template>
        </el-table-column>
        <el-table-column label="排序" width="130">
          <template #default="{ row }">
            <el-input-number
              v-model="row.sort"
              :min="0"
              :max="9999"
              size="small"
              controls-position="right"
              style="width: 104px"
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" fixed="right">
          <template #default="{ $index }">
            <el-button
              link
              type="primary"
              size="small"
              :disabled="$index === 0"
              @click="moveActor($index, -1)"
              >上移</el-button
            >
            <el-button
              link
              type="danger"
              size="small"
              @click="removeActor($index)"
              >移除</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <el-empty
        v-if="!actorLoading && actorList.length === 0"
        description="暂无演职员，点击右上角「添加人员」"
      />
      <div style="margin-top: 10px">
        <el-button
          type="primary"
          :loading="actorSaving"
          :disabled="actorList.length === 0"
          @click="saveActors"
          >保存演职员</el-button
        >
        <span style="margin-left: 10px; font-size: 12px; color: #909399"
          >调整后需点击保存；排序值越小越靠前</span
        >
      </div>
    </el-card>

    <!-- 选择演员 -->
    <el-dialog v-model="actorPickerVisible" title="添加演职员" width="560px">
      <el-form label-width="80px">
        <el-form-item label="人员">
          <el-select
            v-model="pickedActorId"
            filterable
            remote
            clearable
            reserve-keyword
            placeholder="输入姓名搜索"
            :remote-method="searchActors"
            :loading="actorSearching"
            style="width: 100%"
          >
            <el-option
              v-for="item in actorOptions"
              :key="item.actorId"
              :label="item.name + (item.nameEn ? `（${item.nameEn}）` : '')"
              :value="item.actorId"
            >
              <div style="display: flex; align-items: center; gap: 8px">
                <el-avatar v-if="item.avatarUrl" :src="item.avatarUrl" :size="24" />
                <span>{{ item.name }}</span>
                <span v-if="item.nameEn" style="color: #909399; font-size: 12px">{{
                  item.nameEn
                }}</span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>
        <el-form-item label="身份">
          <el-select v-model="pickedRoleType" style="width: 100%">
            <el-option label="导演" value="DIRECTOR" />
            <el-option label="演员" value="ACTOR" />
            <el-option label="编剧" value="WRITER" />
            <el-option label="制片" value="PRODUCER" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="pickedRoleType === 'ACTOR'" label="饰演角色">
          <el-input v-model="pickedCharacterName" placeholder="如：彼得·帕克" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="pickedSort" :min="0" :max="9999" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="actorPickerVisible = false">取消</el-button>
        <el-button
          type="primary"
          :disabled="!pickedActorId"
          @click="confirmAddActor"
          >确定</el-button
        >
      </template>
    </el-dialog>

    <el-card v-if="form.contentId" style="margin-top: 12px">
      <template #header>视频源上传</template>
      <slot
        name="upload-panel"
        :content-id="form.contentId"
        :before-upload="ensureReadyForUpload"
        :on-uploaded="onUploaded"
      />
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import {
  getContentDetail,
  removeContentAsset,
  saveContent,
  updateContent,
  uploadContentAsset
} from "@/api/content";
import { ContentAssetTypeEnum } from "@/enums/contentAsset";
import {
  getActorList,
  listContentActors,
  setContentActors
} from "@/api/metadata";

type ContentType = "MOVIE" | "SERIES";

const props = withDefaults(
  defineProps<{
    pageTitle: string;
    contentType: ContentType;
    backPath: string;
  }>(),
  {
    pageTitle: "内容编辑"
  }
);

const route = useRoute();
const router = useRouter();
const formRef = ref<any>();
const mainPosterInputRef = ref<HTMLInputElement>();
const mixedAssetInputRef = ref<HTMLInputElement>();
const galleryAssetList = ref<string[]>([]);
const uploadedMovieMd5List = ref<string[]>([]);

const isMovie = computed(() => props.contentType === "MOVIE");
const isSeries = computed(() => props.contentType === "SERIES");

const form = ref({
  contentId: undefined as number | undefined,
  contentType: props.contentType,
  title: "",
  originalTitle: "",
  releaseYear: undefined as number | undefined,
  expectedOnlineTime: "",
  description: "",
  mainPosterUrl: "",
  trailerUrl: "",
  posterGalleryJson: "",
  isVipOnly: false,
  trialSeconds: 300,
  expectedEpisodeCount: 0,
  completed: false,
  maxSourceResolution: "4K",
  remark: ""
});

const formRules = {
  title: [{ required: true, message: "请填写标题", trigger: "blur" }]
};

function parseRemarkToList(remark?: string) {
  if (!remark) return [];
  return remark
    .split(",")
    .map(i => i.trim())
    .filter(Boolean);
}

function parseGalleryList(jsonText?: string) {
  if (!jsonText) return [];
  try {
    const parsed = JSON.parse(jsonText);
    return Array.isArray(parsed) ? parsed.filter(Boolean) : [];
  } catch {
    return [];
  }
}

function syncGalleryToForm() {
  form.value.posterGalleryJson = JSON.stringify(galleryAssetList.value);
}

async function ensureReadyForUpload() {
  if (form.value.contentId) return true;
  const ok = await handleSave(true);
  return !!ok;
}

function handleSaveClick() {
  void handleSave();
}

async function handleSave(silent = false, skipValidate = false) {
  if (!formRef.value) return false;
  if (!skipValidate) {
    try {
      await formRef.value.validate();
    } catch {
      return false;
    }
  }
  const payload = {
    ...form.value,
    uploadedMovieMd5List: uploadedMovieMd5List.value
  };
  const req = form.value.contentId
    ? updateContent(payload)
    : saveContent(payload);
  const res = await req;
  if (res.code !== 200) {
    if (!silent) ElMessage.error(res.msg || "保存失败");
    return false;
  }
  if (!form.value.contentId && res.data) {
    form.value.contentId = res.data;
  }
  if (!silent) ElMessage.success(res.msg || "保存成功");
  return true;
}

function goBack() {
  router.push(props.backPath);
}

// ==================== 演职员 ====================
const actorList = ref<any[]>([]);
const actorLoading = ref(false);
const actorSaving = ref(false);
const actorPickerVisible = ref(false);
const actorSearching = ref(false);
const actorOptions = ref<any[]>([]);
const pickedActorId = ref<number | null>(null);
const pickedRoleType = ref("ACTOR");
const pickedCharacterName = ref("");
const pickedSort = ref(0);

/** 加载已关联的演职员 */
async function loadActors() {
  if (!form.value.contentId) return;
  actorLoading.value = true;
  try {
    const res: any = await listContentActors(form.value.contentId);
    if (res?.code === 200) {
      // 兼容后端返回 actorName 或 name 两种字段名
      actorList.value = (res.data || []).map((item: any, idx: number) => ({
        actorId: item.actorId,
        actorName: item.actorName || item.name || "",
        avatarUrl: item.avatarUrl || "",
        roleType: item.roleType || "ACTOR",
        characterName: item.characterName || "",
        sort: item.sort ?? idx
      }));
    }
  } catch {
    // 加载失败不阻塞编辑
  } finally {
    actorLoading.value = false;
  }
}

/** 远程搜索演员 */
async function searchActors(keyword: string) {
  if (!keyword || !keyword.trim()) {
    actorOptions.value = [];
    return;
  }
  actorSearching.value = true;
  try {
    const res: any = await getActorList({
      name: keyword.trim(),
      pageNum: 1,
      pageSize: 20
    });
    if (res?.code === 200) {
      actorOptions.value = res.data?.list || [];
    }
  } catch {
    actorOptions.value = [];
  } finally {
    actorSearching.value = false;
  }
}

function openActorPicker() {
  pickedActorId.value = null;
  pickedRoleType.value = "ACTOR";
  pickedCharacterName.value = "";
  pickedSort.value = actorList.value.length;
  actorOptions.value = [];
  actorPickerVisible.value = true;
}

function confirmAddActor() {
  if (!pickedActorId.value) return;
  // 同一人同一身份不允许重复添加
  const exists = actorList.value.some(
    (a: any) =>
      a.actorId === pickedActorId.value && a.roleType === pickedRoleType.value
  );
  if (exists) {
    ElMessage.warning("该人员已存在相同身份的记录");
    return;
  }
  const picked = actorOptions.value.find(
    (a: any) => a.actorId === pickedActorId.value
  );
  actorList.value.push({
    actorId: pickedActorId.value,
    actorName: picked?.name || "",
    avatarUrl: picked?.avatarUrl || "",
    roleType: pickedRoleType.value,
    characterName:
      pickedRoleType.value === "ACTOR" ? pickedCharacterName.value : "",
    sort: pickedSort.value
  });
  actorPickerVisible.value = false;
}

function removeActor(index: number) {
  actorList.value.splice(index, 1);
}

/** 上移/下移，同时重排 sort 值 */
function moveActor(index: number, offset: number) {
  const target = index + offset;
  if (target < 0 || target >= actorList.value.length) return;
  const temp = actorList.value[index];
  actorList.value[index] = actorList.value[target];
  actorList.value[target] = temp;
  actorList.value.forEach((item: any, i: number) => {
    item.sort = i;
  });
}

async function saveActors() {
  if (!form.value.contentId) {
    ElMessage.warning("请先保存基础信息");
    return;
  }
  actorSaving.value = true;
  try {
    const payload = actorList.value.map((item: any, idx: number) => ({
      actorId: item.actorId,
      roleType: item.roleType,
      characterName: item.characterName || "",
      sort: item.sort ?? idx
    }));
    const res: any = await setContentActors(form.value.contentId, payload);
    if (res?.code === 200) {
      ElMessage.success("演职员已保存");
      await loadActors();
    } else {
      ElMessage.error(res?.msg || "保存失败");
    }
  } catch {
    ElMessage.error("保存失败");
  } finally {
    actorSaving.value = false;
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
      return role || "-";
  }
}

function roleTagType(role?: string) {
  switch (role) {
    case "DIRECTOR":
      return "danger";
    case "ACTOR":
      return "primary";
    case "WRITER":
      return "success";
    case "PRODUCER":
      return "warning";
    default:
      return "info";
  }
}

async function onUploaded(payload: any) {
  if (!payload?.movieMd5) return;
  if (!uploadedMovieMd5List.value.includes(payload.movieMd5)) {
    uploadedMovieMd5List.value.push(payload.movieMd5);
  }
  // 视频上传完成后必须把 md5 绑定到内容，否则播放时查不到（报“未转码完成”）。
  // 此处跳过整表校验直接保存，确保绑定落库；失败则明确提示用户手动保存。
  const ok = await handleSave(true, true);
  if (!ok) {
    ElMessage.error("视频已上传，但绑定到内容失败，请点击「保存基础信息」后重试");
  }
}

function pickMainPosterFile() {
  if (mainPosterInputRef.value) mainPosterInputRef.value.value = "";
  mainPosterInputRef.value?.click();
}

function pickMixedAssetFile() {
  if (mixedAssetInputRef.value) mixedAssetInputRef.value.value = "";
  mixedAssetInputRef.value?.click();
}

async function uploadAssetByType(assetType: ContentAssetTypeEnum, file: File) {
  const ready = await ensureReadyForUpload();
  if (!ready || !form.value.contentId) return;
  const res = await uploadContentAsset(form.value.contentId, assetType, file);
  if (res.code !== 200 || !res.data?.url) {
    ElMessage.error(res.msg || "素材上传失败");
    return;
  }
  const url = res.data.url;
  if (assetType === ContentAssetTypeEnum.MAIN_POSTER) {
    form.value.mainPosterUrl = url;
  } else if (assetType === ContentAssetTypeEnum.TRAILER) {
    form.value.trailerUrl = url;
  } else if (!galleryAssetList.value.includes(url)) {
    galleryAssetList.value.push(url);
    syncGalleryToForm();
  }
  await handleSave(true);
}

async function handleMainPosterPick(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input?.files?.[0];
  if (file) await uploadAssetByType(ContentAssetTypeEnum.MAIN_POSTER, file);
  if (input) input.value = "";
}

async function handleMixedAssetPick(e: Event) {
  const input = e.target as HTMLInputElement;
  const files = Array.from(input?.files || []) as File[];
  for (const file of files) {
    const type = (file.type || "").startsWith("video/")
      ? ContentAssetTypeEnum.TRAILER
      : ContentAssetTypeEnum.GALLERY;
    // eslint-disable-next-line no-await-in-loop
    await uploadAssetByType(type, file);
  }
  if (input) input.value = "";
}

async function removeMainPoster() {
  if (!form.value.contentId || !form.value.mainPosterUrl) return;
  const res = await removeContentAsset(
    form.value.contentId,
    ContentAssetTypeEnum.MAIN_POSTER,
    form.value.mainPosterUrl
  );
  if (res.code === 200) {
    form.value.mainPosterUrl = "";
    await handleSave(true);
  }
}

async function removeTrailer() {
  if (!form.value.contentId || !form.value.trailerUrl) return;
  const res = await removeContentAsset(
    form.value.contentId,
    ContentAssetTypeEnum.TRAILER,
    form.value.trailerUrl
  );
  if (res.code === 200) {
    form.value.trailerUrl = "";
    await handleSave(true);
  }
}

async function removeGalleryAsset(url: string) {
  if (!form.value.contentId) return;
  const res = await removeContentAsset(
    form.value.contentId,
    ContentAssetTypeEnum.GALLERY,
    url
  );
  if (res.code === 200) {
    galleryAssetList.value = galleryAssetList.value.filter(
      item => item !== url
    );
    syncGalleryToForm();
    await handleSave(true);
  }
}

onMounted(async () => {
  const id = Number(route.query.contentId || 0);
  if (!id) return;
  const res = await getContentDetail(id);
  if (res.code === 200 && res.data) {
    form.value = {
      ...form.value,
      ...res.data,
      contentType: props.contentType
    };
    // 视频绑定列表优先取后端返回的 uploadedMovieMd5List，兼容旧数据从 remark 解析
    uploadedMovieMd5List.value =
      res.data.uploadedMovieMd5List?.length
        ? res.data.uploadedMovieMd5List
        : parseRemarkToList(res.data.remark);
    galleryAssetList.value = parseGalleryList(res.data.posterGalleryJson);
    // 已有内容：加载关联演职员
    await loadActors();
  }
});
</script>
