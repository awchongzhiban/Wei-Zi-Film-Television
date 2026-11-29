<template>
  <div class="login-page">
    <div class="login-box">
      <h1 class="logo">微籽影视</h1>
      <p class="sub">登录后即可观看会员影片、收藏与评论</p>

      <el-tabs v-model="active" class="login-tabs">
        <!-- 登录 -->
        <el-tab-pane label="登录" name="login">
          <el-form :model="loginForm" label-position="top" @keyup.enter="doLogin">
            <el-form-item label="账号">
              <el-input
                v-model="loginForm.account"
                placeholder="用户名或手机号"
                autocomplete="username"
              />
            </el-form-item>
            <el-form-item label="密码">
              <el-input
                v-model="loginForm.password"
                type="password"
                placeholder="请输入密码"
                show-password
                autocomplete="current-password"
              />
            </el-form-item>
          </el-form>
          <el-button
            type="primary"
            class="submit-btn"
            :loading="loading"
            @click="doLogin"
            >登录</el-button
          >
        </el-tab-pane>

        <!-- 注册 -->
        <el-tab-pane label="注册" name="register">
          <el-form :model="regForm" label-position="top" @keyup.enter="doRegister">
            <el-form-item label="用户名">
              <el-input v-model="regForm.username" placeholder="4~20位字母/数字/下划线，字母开头" autocomplete="username" />
            </el-form-item>
            <el-form-item label="昵称">
              <el-input v-model="regForm.nickname" placeholder="选填，默认与用户名相同" />
            </el-form-item>
            <el-form-item label="手机号">
              <el-input v-model="regForm.phone" placeholder="选填" maxlength="11" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input
                v-model="regForm.password"
                type="password"
                placeholder="6~20位"
                show-password
                autocomplete="new-password"
              />
            </el-form-item>
            <el-form-item label="确认密码">
              <el-input
                v-model="regForm.confirmPassword"
                type="password"
                placeholder="请再次输入密码"
                show-password
                autocomplete="new-password"
              />
            </el-form-item>
          </el-form>
          <el-button
            type="primary"
            class="submit-btn"
            :loading="loading"
            @click="doRegister"
            >注册并登录</el-button
          >
        </el-tab-pane>
      </el-tabs>

      <p class="hint">注册即表示同意《用户协议》与《隐私政策》</p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from "vue";
import { useRoute, useRouter } from "vue-router";
import { ElMessage } from "element-plus";
import { useUserStore } from "@/stores/user";

const route = useRoute();
const router = useRouter();
const userStore = useUserStore();

const active = ref<"login" | "register">("login");
const loading = ref(false);

const loginForm = ref({ account: "", password: "" });
const regForm = ref({
  username: "",
  nickname: "",
  phone: "",
  password: "",
  confirmPassword: ""
});

function redirectBack() {
  const r = route.query.redirect as string;
  if (r) router.replace(r);
  else router.replace("/channel/choice");
}

async function doLogin() {
  if (!loginForm.value.account.trim()) {
    ElMessage.warning("请输入用户名或手机号");
    return;
  }
  if (!loginForm.value.password) {
    ElMessage.warning("请输入密码");
    return;
  }
  loading.value = true;
  try {
    await userStore.login({
      account: loginForm.value.account.trim(),
      password: loginForm.value.password
    });
    ElMessage.success("登录成功");
    redirectBack();
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : e?.message || "登录失败");
  } finally {
    loading.value = false;
  }
}

async function doRegister() {
  const f = regForm.value;
  if (!f.username.trim()) {
    ElMessage.warning("请输入用户名");
    return;
  }
  // 与后端 UserRegisterParam 的校验规则保持一致，避免无谓的请求往返
  if (!/^[a-zA-Z][a-zA-Z0-9_]{3,19}$/.test(f.username.trim())) {
    ElMessage.warning("用户名需4~20位字母/数字/下划线，且以字母开头");
    return;
  }
  if (f.password.length < 6 || f.password.length > 20) {
    ElMessage.warning("密码长度需6~20位");
    return;
  }
  if (f.password !== f.confirmPassword) {
    ElMessage.warning("两次输入的密码不一致");
    return;
  }
  if (f.phone && !/^1[3-9]\d{9}$/.test(f.phone)) {
    ElMessage.warning("手机号格式不正确");
    return;
  }

  loading.value = true;
  try {
    await userStore.register({
      username: f.username.trim(),
      password: f.password,
      nickname: f.nickname.trim() || undefined,
      phone: f.phone.trim() || undefined
    });
    ElMessage.success("注册成功，已自动登录");
    redirectBack();
  } catch (e: any) {
    ElMessage.error(typeof e === "string" ? e : e?.message || "注册失败");
  } finally {
    loading.value = false;
  }
}
</script>

<style scoped lang="scss">
.login-page {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--wz-bg-hero);
}
.login-box {
  width: 400px;
  background: var(--wz-bg-surface);
  border-radius: var(--wz-radius-lg);
  padding: 32px 28px;
  box-shadow: var(--wz-shadow-lg);
  color: var(--wz-text-primary);
}
.logo {
  text-align: center;
  margin: 0 0 6px;
  font-size: 28px;
  background: var(--wz-vip-gradient);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}
.sub {
  text-align: center;
  color: var(--wz-text-secondary);
  margin: 0 0 18px;
  font-size: 13px;
}
.submit-btn {
  width: 100%;
  margin-top: 8px;
}
.hint {
  margin-top: 16px;
  font-size: 12px;
  color: var(--wz-text-placeholder);
  text-align: center;
}
</style>
