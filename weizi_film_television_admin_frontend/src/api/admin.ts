import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";
import type { DataInfo } from "@/utils/auth";

export type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  message?: string;
  data?: T;
};

export type WeiZiPageResult<T = any> = {
  list: T[];
  total: number;
  pageNum?: number;
  pageSize?: number;
};

export type UserResult = {
  code: number;
  data: DataInfo;
};

/** 登录 */
export const getLogin = (data?: object) => {
  return http.request<UserResult>("post", baseAdminUrlApi("auth/login"), {
    data
  });
};

/** 当前登录管理员信息 */
export const searchAdminInfo = () => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("admin/info"));
};

/** 管理员列表 */
export const searchAdminList = (params?: object) => {
  return http.request<WeiZiResult<WeiZiPageResult>>(
    "get",
    baseAdminUrlApi("admin/list"),
    { params }
  );
};

/** 当前管理员可分配角色标签 */
export const getRoleTagList = () => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("admin/getRoleTagList")
  );
};

/** 管理员详情 */
export const getDetail = (adminId: number) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("admin/getDetail"), {
    params: { adminId }
  });
};

/** 新增管理员 */
export const saveAdmin = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("admin/save"), {
    data
  });
};

/** 更新管理员 */
export const updateAdmin = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("admin/update"), {
    data
  });
};

/** 删除管理员 */
export const removeAdmin = (adminId: number) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("admin/delete"), {
    params: { adminId }
  });
};

/** 更新管理员状态（启用/禁用） */
export const updateAdminStatus = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("admin/updateStatus"), {
    data
  });
};

/** 获取自身详情 */
export const getSelfDetail = () => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("admin/self/getDetail"));
};

/** 更新自身资料 */
export const updateSelfProfile = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("admin/self/update"), {
    data
  });
};

/** 上传自身头像 */
export const uploadSelfAvatar = (data: FormData) => {
  return http.request<WeiZiResult<string>>(
    "post",
    baseAdminUrlApi("admin/self/uploadAvatar"),
    {
      data,
      headers: {
        "Content-Type": "multipart/form-data"
      }
    }
  );
};

/** 上传管理员头像 */
export const uploadAvatar = (data: FormData) => {
  return http.request<WeiZiResult<string>>(
    "post",
    baseAdminUrlApi("admin/uploadAvatar"),
    {
      data,
      headers: {
        "Content-Type": "multipart/form-data"
      }
    }
  );
};
