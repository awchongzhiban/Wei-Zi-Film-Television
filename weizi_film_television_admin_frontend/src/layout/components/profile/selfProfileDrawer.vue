<script setup lang="ts">
import { ref } from "vue";
import { ElMessage } from "element-plus";
import { useAdminStoreHook } from "@/store/modules/admin";
import {
  getSelfDetail,
  updateSelfProfile,
  uploadSelfAvatar
} from "@/api/admin";

const defaultAvatar = "/defaultimg/default_avatar.png";
const adminStore = useAdminStoreHook();
const visible = ref(false);
const loading = ref(false);
const saving = ref(false);
const formRef = ref();
const form = ref({
  nickname: "",
  email: "",
  mobile: "",
  avatar: ""
});

const rules: any = {
  nickname: [{ required: true, message: "请输入昵称", trigger: "blur" }],
  email: [
    {
      type: "email",
      message: "请输入有效的邮箱地址",
      trigger: ["blur", "change"]
    }
  ],
  mobile: [
    {
      pattern: /^[1][3-9][0-9]{9}$/,
      message: "请输入有效的手机号码",
      trigger: ["blur", "change"]
    }
  ]
};

function resolveAvatarUrl(avatar?: string) {
  if (!avatar) return defaultAvatar;
  return avatar;
}

async function openDrawer() {
  visible.value = true;
  loading.value = true;
  try {
    const res = await getSelfDetail();
    if (res.code === 200 && res.data) {
      form.value.nickname = res.data.nickname || "";
      form.value.email = res.data.email || "";
      form.value.mobile = res.data.mobile || "";
      form.value.avatar = res.data.avatar || "";
    } else {
      ElMessage.error(res.msg || res.message || "获取个人信息失败");
    }
  } finally {
    loading.value = false;
  }
}

function closeDrawer() {
  visible.value = false;
}

async function submit() {
  await formRef.value?.validate();
  saving.value = true;
  try {
    const res = await updateSelfProfile({
      nickname: form.value.nickname,
      email: form.value.email,
      mobile: form.value.mobile
    });
    if (res.code === 200) {
      adminStore.SET_PROFILE({
        nickname: form.value.nickname,
        avatar: form.value.avatar || null
      });
      ElMessage.success("个人信息更新成功");
      visible.value = false;
    } else {
      ElMessage.error(res.msg || res.message || "更新失败");
    }
  } finally {
    saving.value = false;
  }
}

function beforeAvatarUpload(file: File) {
  const isJpgOrPng = file.type === "image/jpeg" || file.type === "image/png";
  if (!isJpgOrPng) ElMessage.error("上传头像图片只能是 JPG 或 PNG 格式");
  const isLt2M = file.size / 1024 / 1024 < 2;
  if (!isLt2M) ElMessage.error("上传头像图片大小不能超过 2MB");
  return isJpgOrPng && isLt2M;
}

async function uploadImage(upload: any) {
  const formData = new FormData();
  formData.append("file", upload.file);
  const res = await uploadSelfAvatar(formData);
  if (res.code === 200 && res.data) {
    form.value.avatar = res.data;
    adminStore.SET_PROFILE({ avatar: res.data });
    ElMessage.success("头像上传成功");
    return;
  }
  ElMessage.error(res.msg || res.message || "头像上传失败");
}

defineExpose({ openDrawer });
</script>

<template>
  <el-drawer
    v-model="visible"
    title="编辑自身"
    width="420px"
    :before-close="closeDrawer"
  >
    <div v-loading="loading">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="头像">
          <el-upload
            action="#"
            :show-file-list="false"
            :before-upload="beforeAvatarUpload"
            :http-request="uploadImage"
          >
            <img
              :src="resolveAvatarUrl(form.avatar)"
              class="avatar"
              alt="avatar"
            />
          </el-upload>
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="请输入昵称" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="手机号" prop="mobile">
          <el-input v-model="form.mobile" placeholder="请输入手机号" />
        </el-form-item>
      </el-form>
    </div>
    <template #footer>
      <el-button @click="closeDrawer">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit"
        >保存</el-button
      >
    </template>
  </el-drawer>
</template>

<style scoped>
.avatar {
  width: 88px;
  height: 88px;
  border-radius: 50%;
  object-fit: cover;
  cursor: pointer;
}
</style>
