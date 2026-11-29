import { defineStore } from "pinia";
import { ref, computed } from "vue";
import {
  login as loginApi,
  register as registerApi,
  logout as logoutApi,
  getProfile,
  type LoginParams,
  type RegisterParams
} from "@/api/user";

export interface UserInfo {
  userId: number;
  username: string;
  nickname: string;
  avatar?: string;
  isVip: boolean;
}

/**
 * 用户状态。
 *
 * 此前的实现是"模拟登录"——前端自己拼一个 UZ-{uuid} 的假 token，
 * 后端毫不知情，换浏览器或清缓存身份即丢失，也无法支撑收藏/历史等需要绑定用户的功能。
 *
 * 现改为对接真实后端：
 * - 登录/注册走 /user/auth/** 接口，返回 JWT
 * - token 存 localStorage，由请求拦截器统一带上 Weizi-User-Authorization 头
 * - 刷新页面时用 token 向后端换取最新用户信息，保证状态不过期
 */
export const useUserStore = defineStore(
  "weizi-user",
  () => {
    const token = ref<string>("");
    const userInfo = ref<UserInfo | null>(null);
    /** 是否已尝试过恢复登录态，避免刷新时重复请求 */
    const restored = ref(false);

    const isLogin = computed(() => !!token.value && !!userInfo.value);

    /** 登录：成功后立即拉取用户信息 */
    async function login(params: LoginParams) {
      const res: any = await loginApi(params);
      if (res?.data?.code !== 200 || !res.data.data) {
        throw new Error(res?.data?.msg || "登录失败");
      }
      const data = res.data.data;
      token.value = data.token;
      localStorage.setItem("weiziUserToken", data.token);
      await fetchProfile();
      return userInfo.value;
    }

    /** 注册：后端注册成功后自动登录，这里直接复用登录态写入逻辑 */
    async function register(params: RegisterParams) {
      const res: any = await registerApi(params);
      if (res?.data?.code !== 200 || !res.data.data) {
        throw new Error(res?.data?.msg || "注册失败");
      }
      const data = res.data.data;
      token.value = data.token;
      localStorage.setItem("weiziUserToken", data.token);
      await fetchProfile();
      return userInfo.value;
    }

    /** 用 token 换取用户信息 */
    async function fetchProfile() {
      try {
        const res: any = await getProfile();
        if (res?.data?.code === 200 && res.data.data) {
          const d = res.data.data;
          userInfo.value = {
            userId: d.userId,
            username: d.username,
            nickname: d.nickname || d.username,
            avatar: d.avatar,
            isVip: !!d.isVip
          };
        } else {
          // token 失效或过期，清理本地状态
          clearLocal();
        }
      } catch {
        clearLocal();
      }
      return userInfo.value;
    }

    /**
     * 刷新页面时恢复登录态。
     * 只执行一次（restored 标记），避免每个组件都触发一次请求。
     */
    async function restore() {
      if (restored.value) return userInfo.value;
      restored.value = true;
      const saved = localStorage.getItem("weiziUserToken");
      if (!saved) {
        return null;
      }
      token.value = saved;
      return await fetchProfile();
    }

    async function logout() {
      try {
        await logoutApi();
      } catch {
        // 后端登出失败也要清理本地，否则用户点了退出却还是登录态
      }
      clearLocal();
    }

    /** 更新昵称/头像后刷新本地状态 */
    async function refresh() {
      if (!token.value) return null;
      return await fetchProfile();
    }

    function clearLocal() {
      token.value = "";
      userInfo.value = null;
      localStorage.removeItem("weiziUserToken");
    }

    return {
      token,
      userInfo,
      isLogin,
      restored,
      login,
      register,
      logout,
      restore,
      refresh,
      clearLocal
    };
  },
  {
    persist: {
      key: "weizi-user",
      storage: localStorage,
      paths: ["token", "userInfo"]
    }
  }
);
