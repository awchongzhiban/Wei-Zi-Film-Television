import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

// ===================== 演员/导演 =====================
export const getActorList = (params?: object) =>
  http.request<WeiZiResult>("get", baseAdminUrlApi("metadata/actor/list"), {
    params
  });

export const getActorDetail = (actorId: number) =>
  http.request<WeiZiResult>("get", baseAdminUrlApi("metadata/actor/detail"), {
    params: { actorId }
  });

export const saveActor = (data?: object) =>
  http.request<WeiZiResult>("post", baseAdminUrlApi("metadata/actor/save"), {
    data
  });

export const updateActor = (data?: object) =>
  http.request<WeiZiResult>("post", baseAdminUrlApi("metadata/actor/update"), {
    data
  });

export const deleteActor = (actorId: number) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/actor/delete"),
    { params: { actorId } }
  );

export const getActorContents = (actorId: number, roleType?: string) =>
  http.request<WeiZiResult>("get", baseAdminUrlApi("metadata/actor/contents"), {
    params: { actorId, roleType }
  });

/**
 * 上传演员头像。
 * 传入 actorId 时会同时更新该演员头像并删除旧图；
 * 不传 actorId 时仅上传并返回 URL（供新增表单使用）。
 */
export const uploadActorAvatar = (data: FormData) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/actor/uploadAvatar"),
    {
      data,
      headers: { "Content-Type": "multipart/form-data" }
    }
  );

// ===================== 分类 =====================
export const getCategoryTree = (params?: object) =>
  http.request<WeiZiResult>("get", baseAdminUrlApi("metadata/category/tree"), {
    params
  });

export const saveCategory = (data?: object) =>
  http.request<WeiZiResult>("post", baseAdminUrlApi("metadata/category/save"), {
    data
  });

export const updateCategory = (data?: object) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/category/update"),
    { data }
  );

export const deleteCategory = (categoryId: number) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/category/delete"),
    { params: { categoryId } }
  );

export const getCategoryContents = (categoryId: number) =>
  http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("metadata/category/contents"),
    { params: { categoryId } }
  );

// ===================== 内容-演员 关联 =====================
export const bindActor = (data?: object) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/actor/bind"),
    { data }
  );

export const unbindActor = (params?: object) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/actor/unbind"),
    { params }
  );

export const setContentActors = (contentId: number, actors: Array<object>) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/actor/set"),
    { params: { contentId }, data: actors }
  );

export const listContentActors = (contentId: number) =>
  http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("metadata/relation/actor/list"),
    { params: { contentId } }
  );

// ===================== 内容-分类 关联 =====================
export const bindCategory = (data?: object) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/category/bind"),
    { data }
  );

export const unbindCategory = (params?: object) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/category/unbind"),
    { params }
  );

export const setContentCategories = (contentId: number, categoryIds: Array<number>) =>
  http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("metadata/relation/category/set"),
    { params: { contentId }, data: categoryIds }
  );

export const listContentCategories = (contentId: number) =>
  http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("metadata/relation/category/list"),
    { params: { contentId } }
  );

// ===================== 一次性写入（Python 抓取豆瓣后整体落库）=====================
export const setContentRelation = (data?: object) =>
  http.request<WeiZiResult>("post", baseAdminUrlApi("metadata/relation/set"), {
    data
  });
