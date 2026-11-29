<template>
  <div>
    <el-card shadow="never">
      <el-form :inline="true" @submit.prevent>
        <el-form-item label="名称">
          <el-input
            v-model="query.name"
            placeholder="演员/导演名"
            clearable
            style="width: 200px"
            @keyup.enter="onSearch"
          />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="resetQuery">重置</el-button>
          <el-button type="success" @click="openDialog()">新增</el-button>
        </el-form-item>
      </el-form>

      <el-table :data="tableData" border stripe v-loading="loading">
        <el-table-column prop="actorId" label="ID" width="80" />
        <el-table-column label="头像" width="64">
          <template #default="{ row }">
            <el-avatar
              v-if="row.avatarUrl"
              :src="row.avatarUrl"
              :size="40"
            />
          </template>
        </el-table-column>
        <el-table-column prop="name" label="名称" min-width="120" />
        <el-table-column prop="nameEn" label="英文名" min-width="120" />
        <el-table-column label="性别" width="70">
          <template #default="{ row }">
            <span v-if="row.gender === 'MALE'">男</span>
            <span v-else-if="row.gender === 'FEMALE'">女</span>
            <span v-else style="color: #c0c4cc">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="sourceType" label="来源" width="90">
          <template #default="{ row }">
            <el-tag v-if="row.sourceType === 'DOUBAN'" type="success">豆瓣</el-tag>
            <el-tag v-else-if="row.sourceType === 'MANUAL'" type="info">人工</el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="contentCount" label="作品数" width="80" />
        <el-table-column label="操作" width="240" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openWorks(row)">作品</el-button>
            <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
            <el-button link type="danger" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        class="mt-4"
        background
        layout="total, prev, pager, next"
        :total="total"
        :page-size="query.pageSize"
        :current-page="query.pageNum"
        @current-change="onPageChange"
      />
    </el-card>

    <!-- 新增/编辑 -->
    <el-dialog
      v-model="dialogVisible"
      :title="form.actorId ? '编辑演员/导演' : '新增演员/导演'"
      width="520px"
    >
      <el-form :model="form" label-width="80px">
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="必填" />
        </el-form-item>
        <el-form-item label="英文名">
          <el-input v-model="form.nameEn" />
        </el-form-item>
        <el-form-item label="别名">
          <el-input v-model="form.nameAlias" />
        </el-form-item>
        <el-form-item label="性别">
          <el-select v-model="form.gender" clearable placeholder="可选" style="width: 120px">
            <el-option label="男" value="MALE" />
            <el-option label="女" value="FEMALE" />
            <el-option label="未知" value="UNKNOWN" />
          </el-select>
        </el-form-item>
        <el-form-item label="出生日期">
          <el-date-picker
            v-model="form.birthday"
            type="date"
            value-format="YYYY-MM-DD"
            placeholder="选择日期"
            clearable
            style="width: 180px"
          />
        </el-form-item>
        <el-form-item label="出生地">
          <el-input v-model="form.birthplace" />
        </el-form-item>
        <el-form-item label="来源">
          <el-select v-model="form.sourceType" clearable placeholder="可选">
            <el-option label="豆瓣" value="DOUBAN" />
            <el-option label="人工" value="MANUAL" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源ID">
          <el-input v-model="form.sourceId" placeholder="豆瓣 ID" />
        </el-form-item>
        <el-form-item label="头像">
          <div style="display: flex; align-items: center; gap: 12px">
            <el-avatar v-if="form.avatarUrl" :src="form.avatarUrl" :size="56" />
            <div v-else class="avatar-placeholder">无</div>
            <div>
              <!-- 新增时先上传拿到 URL；编辑时直接上传到该演员并即时生效 -->
              <el-upload
                :show-file-list="false"
                :before-upload="beforeAvatarUpload"
                :http-request="handleAvatarUpload"
                accept="image/*"
              >
                <el-button size="small" type="primary" :loading="avatarUploading">
                  上传头像
                </el-button>
              </el-upload>
              <div style="font-size: 12px; color: #909399; margin-top: 4px">
                支持 JPG/PNG，不超过 5MB
              </div>
            </div>
            <el-button
              v-if="form.avatarUrl"
              size="small"
              type="danger"
              link
              @click="form.avatarUrl = ''"
              >移除</el-button
            >
          </div>
        </el-form-item>
        <el-form-item label="简介">
          <el-input
            v-model="form.biography"
            type="textarea"
            :rows="3"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" @click="onSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 作品 -->
    <el-dialog v-model="worksVisible" :title="worksTitle" width="760px">
      <el-table :data="worksData" border stripe>
        <el-table-column prop="contentId" label="ID" width="80" />
        <el-table-column prop="title" label="标题" min-width="160" />
        <el-table-column prop="contentType" label="类型" width="90" />
        <el-table-column prop="releaseYear" label="年份" width="80" />
        <el-table-column prop="roleType" label="身份" width="100">
          <template #default="{ row }">
            <el-tag>{{ roleLabel(row.roleType) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="characterName" label="饰演" min-width="100" />
        <el-table-column label="海报" width="64">
          <template #default="{ row }">
            <el-avatar
              v-if="row.mainPosterUrl"
              :src="row.mainPosterUrl"
              :size="40"
              shape="square"
            />
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="worksData.length === 0" description="暂无关联作品" />
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from "vue";
import { ElMessage, ElMessageBox } from "element-plus";
import {
  getActorList,
  saveActor,
  updateActor,
  deleteActor,
  getActorContents,
  uploadActorAvatar
} from "@/api/metadata";

const query = reactive({ name: "", pageNum: 1, pageSize: 20 });
const tableData = ref<any[]>([]);
const total = ref(0);
const loading = ref(false);

async function loadData() {
  loading.value = true;
  try {
    const res: any = await getActorList({ ...query });
    if (res.code === 200) {
      tableData.value = res.data.list || [];
      total.value = res.data.total || 0;
    }
  } finally {
    loading.value = false;
  }
}

function onSearch() {
  query.pageNum = 1;
  loadData();
}
function resetQuery() {
  query.name = "";
  onSearch();
}
function onPageChange(page: number) {
  query.pageNum = page;
  loadData();
}

const dialogVisible = ref(false);
const form = reactive({
  actorId: null as number | null,
  name: "",
  nameEn: "",
  nameAlias: "",
  gender: "",
  birthday: "",
  birthplace: "",
  sourceType: "",
  sourceId: "",
  avatarUrl: "",
  biography: "",
  sort: 0
});

function openDialog(row?: any) {
  if (row) {
    Object.assign(form, row, { actorId: row.actorId });
  } else {
    Object.assign(form, {
      actorId: null,
      name: "",
      nameEn: "",
      nameAlias: "",
      gender: "",
      birthday: "",
      birthplace: "",
      sourceType: "",
      sourceId: "",
      avatarUrl: "",
      biography: "",
      sort: 0
    });
  }
  dialogVisible.value = true;
}

async function onSubmit() {
  if (!form.name) {
    ElMessage.warning("请填写名称");
    return;
  }
  const api = form.actorId ? updateActor : saveActor;
  const res: any = await api({ ...form });
  if (res.code === 200) {
    ElMessage.success("保存成功");
    dialogVisible.value = false;
    loadData();
  } else {
    ElMessage.error(res.msg || "保存失败");
  }
}

async function onDelete(row: any) {
  await ElMessageBox.confirm(`确认删除「${row.name}」？`, "提示", {
    type: "warning"
  });
  const res: any = await deleteActor(row.actorId);
  if (res.code === 200) {
    ElMessage.success("已删除");
    loadData();
  } else {
    ElMessage.error(res.msg || "删除失败");
  }
}

const worksVisible = ref(false);
const worksTitle = ref("");
const worksData = ref<any[]>([]);
async function openWorks(row: any) {
  worksTitle.value = `${row.name} 的作品`;
  const res: any = await getActorContents(row.actorId);
  worksData.value = res.data || [];
  worksVisible.value = true;
}

// ==================== 头像上传 ====================
const avatarUploading = ref(false);

function beforeAvatarUpload(file: File) {
  const isImage = (file.type || "").startsWith("image/");
  if (!isImage) {
    ElMessage.error("仅支持图片文件");
    return false;
  }
  const maxSize = 5 * 1024 * 1024;
  if (file.size > maxSize) {
    ElMessage.error("图片大小不能超过 5MB");
    return false;
  }
  return true;
}

/**
 * 自定义上传：绕过 el-upload 默认提交行为，走我们自己的接口。
 * 编辑态（有 actorId）时后端会直接更新演员头像并删除旧图；
 * 新增态仅返回 URL 填入表单，随后续“确定”一起保存。
 */
async function handleAvatarUpload(options: any) {
  const file = options?.file as File;
  if (!file) return;
  avatarUploading.value = true;
  try {
    const fd = new FormData();
    fd.append("file", file);
    if (form.actorId) fd.append("actorId", String(form.actorId));
    const res: any = await uploadActorAvatar(fd);
    if (res?.code === 200 && res.data) {
      form.avatarUrl = res.data;
      ElMessage.success("头像上传成功");
    } else {
      ElMessage.error(res?.msg || "上传失败");
    }
  } catch {
    ElMessage.error("上传失败");
  } finally {
    avatarUploading.value = false;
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

onMounted(loadData);
</script>

<style scoped lang="scss">
.avatar-placeholder {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: #f0f2f5;
  color: #c0c4cc;
  font-size: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>
