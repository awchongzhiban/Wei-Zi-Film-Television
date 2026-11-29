import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";
import { ContentAssetTypeEnum } from "@/enums/contentAsset";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

/** 内容列表 */
export const getContentList = (params?: object) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("content/list"), {
    params
  });
};

/** 内容详情 */
export const getContentDetail = (contentId: number) => {
  return http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("content/getDetail"),
    {
      params: { contentId }
    }
  );
};

/** 新增内容 */
export const saveContent = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("content/save"), {
    data
  });
};

/** 更新内容 */
export const updateContent = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("content/update"), {
    data
  });
};

/** 删除内容（电影/电视剧） */
export const deleteContent = (contentId: number) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("content/delete"),
    {
      params: { contentId }
    },
    {
      timeout: 120000
    }
  );
};

/** 剧集列表 */
export const getEpisodeList = (params?: object) => {
  return http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("content/episode/list"),
    {
      params
    }
  );
};

/** 剧集详情 */
export const getEpisodeDetail = (episodeId: number) => {
  return http.request<WeiZiResult>(
    "get",
    baseAdminUrlApi("content/episode/getDetail"),
    {
      params: { episodeId }
    }
  );
};

/** 新增剧集 */
export const saveEpisode = (data?: object) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("content/episode/save"),
    {
      data
    }
  );
};

/** 更新剧集 */
export const updateEpisode = (data?: object) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("content/episode/update"),
    {
      data
    }
  );
};

/** 剧集排序保存 */
export const sortEpisode = (
  data?: Array<{ episodeId: number; sortOrder: number }>
) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("content/episode/sort"),
    {
      data
    }
  );
};

/** 内容素材上传（MAIN_POSTER/TRAILER/GALLERY） */
export const uploadContentAsset = (
  contentId: number,
  assetType: ContentAssetTypeEnum,
  file: File
) => {
  const data = new FormData();
  data.append("contentId", String(contentId));
  data.append("assetType", assetType);
  data.append("file", file);
  return http.request<WeiZiResult<{ url: string }>>(
    "post",
    baseAdminUrlApi("content/asset/upload"),
    { data }
  );
};

/** 内容素材移除（MAIN_POSTER/TRAILER/GALLERY） */
export const removeContentAsset = (
  contentId: number,
  assetType: ContentAssetTypeEnum,
  assetUrl: string
) => {
  return http.request<WeiZiResult>(
    "post",
    baseAdminUrlApi("content/asset/remove"),
    {
      params: { contentId, assetType, assetUrl }
    }
  );
};
