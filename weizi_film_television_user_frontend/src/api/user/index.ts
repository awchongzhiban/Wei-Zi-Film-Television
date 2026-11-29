import request from "@/utils/request";

/** 登录/注册返回的用户信息 */
export interface UserLoginResult {
  token: string;
  expireDays: number;
  userId: number;
  username: string;
  nickname: string;
  avatar?: string;
  isVip: boolean;
}

export interface LoginParams {
  account: string;
  password: string;
}

export interface RegisterParams {
  username: string;
  password: string;
  nickname?: string;
  phone?: string;
}

/** 注册（成功后自动登录并返回 token） */
export function register(data: RegisterParams) {
  return request({
    url: "/auth/register",
    method: "post",
    data
  });
}

/** 登录 */
export function login(data: LoginParams) {
  return request({
    url: "/auth/login",
    method: "post",
    data
  });
}

/** 登出 */
export function logout() {
  return request({
    url: "/auth/logout",
    method: "post"
  });
}

/** 获取当前登录用户信息 */
export function getProfile() {
  return request({
    url: "/auth/profile",
    method: "get"
  });
}

/** 修改昵称/头像 */
export function updateProfile(data: { nickname?: string; avatar?: string }) {
  return request({
    url: "/auth/profile",
    method: "post",
    data
  });
}

/** 检查用户名是否已存在 */
export function checkUsername(username: string) {
  return request({
    url: "/auth/check-username",
    method: "get",
    params: { username }
  });
}

/** 修改密码（成功后后端会强制重新登录） */
export function changePassword(data: {
  oldPassword: string;
  newPassword: string;
  confirmPassword: string;
}) {
  return request({
    url: "/auth/password",
    method: "post",
    data
  });
}

/**
 * 上传头像（multipart）。
 * 成功后返回头像的可访问 URL；后端同时已把新头像写入登录态，
 * 前端应刷新一次 profile 以同步右上角头像。
 */
export function uploadAvatar(file: File) {
  const form = new FormData();
  form.append("file", file);
  return request({
    url: "/auth/avatar",
    method: "post",
    data: form,
    headers: { "Content-Type": "multipart/form-data" }
  });
}
