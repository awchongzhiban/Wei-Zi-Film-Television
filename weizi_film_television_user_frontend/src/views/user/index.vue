<template>
  <div class="user-page">
    <!-- 用户信息 -->
    <div class="user-card">
      <!-- 头像：点击即可更换。没有头像时显示昵称首字母兜底 -->
      <div class="avatar-wrap" @click="triggerAvatarPick" title="点击更换头像">
        <el-avatar :size="64" class="avatar" :src="avatarUrl || undefined">
          {{ initial }}
        </el-avatar>
        <div class="avatar-mask">更换</div>
      </div>
      <input
        ref="avatarInputRef"
        type="file"
        accept="image/*"
        style="display: none"
        @change="onAvatarPicked"
      />
      <div class="meta">
        <div class="nick">{{ userStore.userInfo?.nickname }}</div>
        <div class="role">
          <el-tag v-if="userStore.userInfo?.isVip" type="warning" size="small">会员</el-tag>
          <el-tag v-else size="small">普通用户</el-tag>
          <span class="uuid">ID：{{ userStore.userInfo?.userId }}</span>
        </div>
      </div>
      <el-button text type="danger" @click="doLogout">退出登录</el-button>
    </div>

    <el-tabs v-model="activeTab" class="user-tabs">
      <!-- ============ 我的资料 ============ -->
      <el-tab-pane label="我的资料" name="profile">
        <el-form
          ref="profileFormRef"
          :model="profileForm"
          :rules="profileRules"
          label-width="88px"
          class="profile-form"
        >
          <el-form-item label="登录账号">
            <el-input :model-value="userStore.userInfo?.username" disabled />
            <div class="field-tip">账号用于登录，暂不支持修改</div>
          </el-form-item>
          <el-form-item label="昵称" prop="nickname">
            <el-input
              v-model="profileForm.nickname"
              maxlength="20"
              show-word-limit
              placeholder="给自己起个好认的名字"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="savingProfile" @click="saveProfile">
              保存资料
            </el-button>
          </el-form-item>
        </el-form>

        <div class="quick-links">
          <div class="quick-item" @click="router.push('/user/favorites')">
            <el-icon class="quick-icon"><Star /></el-icon>
            <div class="quick-text">
              <div class="quick-name">我的收藏</div>
              <div class="quick-count">{{ favoriteCount }} 部影片</div>
            </div>
          </div>
          <div class="quick-item" @click="router.push('/user/history')">
            <el-icon class="quick-icon"><Clock /></el-icon>
            <div class="quick-text">
              <div class="quick-name">观看历史</div>
              <div class="quick-count">{{ historyCount }} 条记录</div>
            </div>
          </div>
        </div>
      </el-tab-pane>

      <!-- ============ 修改密码 ============ -->
      <el-tab-pane label="修改密码" name="password">
        <el-form
          ref="pwdFormRef"
          :model="pwdForm"
          :rules="pwdRules"
          label-width="88px"
          class="profile-form"
        >
          <el-form-item label="原密码" prop="oldPassword">
            <el-input
              v-model="pwdForm.oldPassword"
              type="password"
              show-password
              placeholder="请输入当前使用的密码"
            />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input
              v-model="pwdForm.newPassword"
              type="password"
              show-password
              placeholder="6~20 位"
            />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input
              v-model="pwdForm.confirmPassword"
              type="password"
              show-password
              placeholder="再输入一次新密码"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="changingPwd" @click="savePassword">
              修改密码
            </el-button>
            <el-button @click="resetPwdForm">重置</el-button>
          </el-form-item>
        </el-form>
        <!-- 改密成功后后端会让登录态失效，这里提前说清楚，避免用户以为是出错了 -->
        <el-alert
          type="info"
          :closable="false"
          title="提示"
          description="修改成功后需要重新登录一次。"
          show-icon
        />
      </el-tab-pane>

      <!-- ============ 上传投稿 ============ -->
      <el-tab-pane label="上传投稿" name="upload">
        <el-row :gutter="16">
          <!-- 移动端占满一整行，避免两栏被压成窄条没法用 -->
          <el-col :xs="24" :sm="24" :md="12">
            <el-card class="panel" shadow="never">
              <template #header>
                <span class="panel-title">上传视频（保存到服务器存储点 F 盘）</span>
              </template>
              <el-upload
                drag
                :auto-upload="false"
                :show-file-list="true"
                accept="video/*"
                :on-change="onFileChange"
              >
                <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
                <div class="el-upload__text">将视频文件拖到此处，或<em>点击选择</em></div>
                <template #tip>
                  <div class="upload-tip">
                    演示环境：文件将保存到 F 盘（老旧机械盘）模拟的服务器存储点。
                  </div>
                </template>
              </el-upload>

              <el-progress
                v-if="uploading"
                :percentage="progress"
                :status="progress >= 100 ? 'success' : ''"
                style="margin-top: 12px"
              />
              <el-button
                type="primary"
                class="upload-btn"
                :disabled="!selectedFile || uploading"
                @click="doUpload"
              >
                {{ uploading ? '上传中…' : '开始上传' }}
              </el-button>
              <el-alert
                v-if="uploadResult"
                type="success"
                :closable="false"
                :title="uploadResult"
                style="margin-top: 12px"
              />
            </el-card>
          </el-col>

          <el-col :xs="24" :sm="24" :md="12">
            <el-card class="panel" shadow="never">
              <template #header>
                <span class="panel-title">我的投稿</span>
                <el-button text :icon="Refresh" @click="loadUploads">刷新</el-button>
              </template>
              <el-table :data="uploads" stripe empty-text="暂无上传记录" max-height="320">
                <el-table-column prop="originalName" label="文件名" show-overflow-tooltip />
                <el-table-column prop="time" label="日期" width="120" />
                <el-table-column label="大小" width="100">
                  <template #default="{ row }">{{ formatSize(row.size) }}</template>
                </el-table-column>
              </el-table>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, reactive } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { UploadFilled, Refresh, Star, Clock } from '@element-plus/icons-vue'
import { useUserStore } from '@/stores/user'
import { uploadUserVideo, listUserUploads } from '@/api/movie'
import { getFavoriteCount, getHistoryList } from '@/api/interaction'
import { updateProfile, changePassword, uploadAvatar } from '@/api/user'

const router = useRouter()
const userStore = useUserStore()

const initial = computed(() => (userStore.userInfo?.nickname || 'U').charAt(0).toUpperCase())
// 后端返回的 avatar 已是带签名的可访问 URL，可直接用于 img src
const avatarUrl = computed(() => (userStore.userInfo as any)?.avatar || '')

const activeTab = ref('profile')

/* ============================ 我的资料 ============================ */
const profileFormRef = ref()
const savingProfile = ref(false)
const profileForm = reactive({ nickname: '' })

const profileRules = {
  nickname: [
    { required: true, message: '请输入昵称', trigger: 'blur' },
    { min: 1, max: 20, message: '昵称长度需在 20 个字符以内', trigger: 'blur' }
  ]
}

async function saveProfile() {
  if (!profileFormRef.value) return
  try {
    await profileFormRef.value.validate()
  } catch {
    return
  }
  savingProfile.value = true
  try {
    const res: any = await updateProfile({ nickname: profileForm.nickname.trim() })
    if (res?.code === 200) {
      ElMessage.success('资料已保存')
      // 后端已刷新登录态缓存，这里同步到本地 store，让右上角立刻生效
      await refreshUserInfo()
    } else {
      ElMessage.error(res?.msg || '保存失败')
    }
  } catch (e) {
    ElMessage.error('保存失败，请稍后重试')
  } finally {
    savingProfile.value = false
  }
}

/**
 * 重新拉取用户信息（头像/昵称变更后同步全局状态）。
 *
 * 直接复用 store 的 fetchProfile：它内部会正确解析响应结构并写入 userInfo，
 * 这样右上角头像、昵称等所有引用 store 的地方都会一起更新，
 * 而不用再手动拼一遍字段映射。
 */
async function refreshUserInfo() {
  try {
    // store 的 refresh() 内部会调用 fetchProfile 并写回 userInfo，
    // 因此右上角头像、昵称等所有引用 store 的地方会一起更新
    await userStore.refresh()
  } catch {
    /* 刷新失败不影响主流程，下次进入页面会重新拉取 */
  }
}

/* ============================ 头像上传 ============================ */
const avatarInputRef = ref<HTMLInputElement | null>(null)
const uploadingAvatar = ref(false)

function triggerAvatarPick() {
  avatarInputRef.value?.click()
}

async function onAvatarPicked(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  // 先清空 value：否则连续选同一个文件时不会再触发 change
  input.value = ''
  if (!file) return

  if (!file.type.startsWith('image/')) {
    ElMessage.error('请选择图片文件')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return
  }

  uploadingAvatar.value = true
  try {
    const res: any = await uploadAvatar(file)
    if (res?.code === 200) {
      ElMessage.success('头像已更新')
      await refreshUserInfo()
    } else {
      ElMessage.error(res?.msg || '头像上传失败')
    }
  } catch (err) {
    ElMessage.error('头像上传失败，请稍后重试')
  } finally {
    uploadingAvatar.value = false
  }
}

/* ============================ 修改密码 ============================ */
const pwdFormRef = ref()
const changingPwd = ref(false)
const pwdForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 20, message: '新密码长度需为 6~20 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule: any, value: string, callback: any) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的新密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

async function savePassword() {
  if (!pwdFormRef.value) return
  try {
    await pwdFormRef.value.validate()
  } catch {
    return
  }
  changingPwd.value = true
  try {
    const res: any = await changePassword({
      oldPassword: pwdForm.oldPassword,
      newPassword: pwdForm.newPassword,
      confirmPassword: pwdForm.confirmPassword
    })
    if (res?.code === 200) {
      ElMessage.success('密码已修改，请重新登录')
      resetPwdForm()
      // 后端已使原 token 失效，这里必须清本地状态并回登录页，
      // 否则用户继续操作时每个请求都会 401
      setTimeout(() => {
        userStore.logout()
        router.replace('/login')
      }, 800)
    } else {
      ElMessage.error(res?.msg || '修改失败')
    }
  } catch (e) {
    ElMessage.error('修改失败，请稍后重试')
  } finally {
    changingPwd.value = false
  }
}

function resetPwdForm() {
  pwdForm.oldPassword = ''
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdFormRef.value?.clearValidate?.()
}

const selectedFile = ref<File | null>(null)
const uploading = ref(false)
const progress = ref(0)
const uploadResult = ref('')
const uploads = ref<any[]>([])
const favoriteCount = ref(0)
const historyCount = ref(0)

async function loadCounts() {
  try {
    const favRes: any = await getFavoriteCount()
    if (favRes?.data?.code === 200) favoriteCount.value = Number(favRes.data.data) || 0
  } catch { /* ignore */ }
  try {
    const hisRes: any = await getHistoryList({ pageNum: 1, pageSize: 1 })
    if (hisRes?.data?.code === 200) {
      historyCount.value = Number(hisRes.data.data?.total) || 0
    }
  } catch { /* ignore */ }
}

function onFileChange(file: any) {
  if (file.raw) {
    selectedFile.value = file.raw
    uploadResult.value = ''
  }
}

async function doUpload() {
  if (!selectedFile.value) return
  const form = new FormData()
  form.append('file', selectedFile.value)
  form.append('userUuid', String(userStore.userInfo?.userId || 'anonymous'))
  uploading.value = true
  progress.value = 0
  try {
    const res = await uploadUserVideo(form, (p: number) => (progress.value = p))
    if (res?.code === 200) {
      uploadResult.value = typeof res.data === 'string' ? res.data : '上传成功'
      ElMessage.success('上传成功')
      selectedFile.value = null
      await loadUploads()
    } else {
      ElMessage.error(res?.msg || '上传失败')
    }
  } catch (e) {
    ElMessage.error('上传失败，请检查后端服务是否启动')
  } finally {
    uploading.value = false
  }
}

async function loadUploads() {
  try {
    const res = await listUserUploads(String(userStore.userInfo?.userId || 'anonymous'))
    if (res?.code === 200 && res?.data) {
      uploads.value = res.data
    }
  } catch (e) { /* ignore */ }
}

function formatSize(bytes: number): string {
  if (!bytes) return '-'
  const mb = bytes / 1024 / 1024
  return mb >= 1 ? mb.toFixed(1) + ' MB' : (bytes / 1024).toFixed(0) + ' KB'
}

function doLogout() {
  userStore.logout()
  router.replace('/channel/choice')
}

onMounted(() => {
  // 表单初始值取自全局登录态；若 store 里还没有（如刷新后尚未拉取），先拉一次
  profileForm.nickname = userStore.userInfo?.nickname || ''
  refreshUserInfo().then(() => {
    profileForm.nickname = userStore.userInfo?.nickname || profileForm.nickname
  })
  loadUploads()
  loadCounts()
})
</script>

<style scoped lang="scss">
.user-page {
  padding: 24px 32px 40px;
  max-width: 1100px;
  margin: 0 auto;
}
.user-card {
  display: flex;
  align-items: center;
  gap: 16px;
  background: #1c1c1c;
  border-radius: 12px;
  padding: 18px 22px;
  margin-bottom: 18px;
  color: #fff;
}
.avatar-wrap {
  position: relative;
  cursor: pointer;
  flex: 0 0 auto;
}
.avatar {
  background: linear-gradient(135deg, #0098ff, #43e700);
  font-size: 26px;
}
/* 悬停才提示"更换"，平时保持干净的头像展示 */
.avatar-mask {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: opacity 0.2s ease;
}
.avatar-wrap:hover .avatar-mask {
  opacity: 1;
}
.user-tabs {
  margin-top: 4px;
}
.profile-form {
  max-width: 460px;
  margin-bottom: 18px;
}
.field-tip {
  margin-top: 4px;
  font-size: 12px;
  color: rgba(255, 255, 255, 0.4);
  line-height: 1.5;
}
.meta {
  flex: 1;
}
.nick {
  font-size: 18px;
  font-weight: 600;
}
.role {
  margin-top: 6px;
  display: flex;
  align-items: center;
  gap: 10px;
  color: rgba(255, 255, 255, 0.6);
  font-size: 13px;
}
.panel {
  background: #1c1c1c;
  border: none;
  color: #fff;
}
.panel-title {
  color: #fff;
  font-weight: 600;
}
.quick-links {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
}
.quick-item {
  flex: 1;
  min-width: 200px;
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 18px;
  background: rgba(255, 255, 255, 0.04);
  border-radius: 10px;
  cursor: pointer;
  transition: background 0.2s ease, transform 0.2s ease;
}
.quick-item:hover {
  background: rgba(255, 255, 255, 0.08);
  transform: translateY(-2px);
}
.quick-icon {
  font-size: 30px;
  color: #fb7299;
}
.quick-text {
  flex: 1;
  min-width: 0;
}
.quick-name {
  font-size: 15px;
  font-weight: 600;
  color: #fff;
}
.quick-count {
  margin-top: 4px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.5);
}
.upload-btn {
  margin-top: 12px;
  width: 100%;
}
.upload-tip {
  color: rgba(255, 255, 255, 0.45);
  font-size: 12px;
  margin-top: 6px;
}
:deep(.el-card__header) {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

/* 移动端：缩窄留白、表单占满宽度。上传区两栏由 el-col 的响应式属性处理 */
@media (max-width: 768px) {
  .user-page {
    padding: 12px 12px 32px;
  }
  .profile-form {
    max-width: 100%;
  }
}
</style>
