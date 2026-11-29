import { http } from "@/utils/http";
import { baseAdminUrlApi } from "@/api/utils";

type WeiZiResult<T = any> = {
  code: number;
  msg?: string;
  data?: T;
};

/** 分页查询弹幕 */
export const getDanmakuList = (params?: object) => {
  return http.request<WeiZiResult>("get", baseAdminUrlApi("danmaku/list"), {
    params
  });
};

/** 屏蔽弹幕 */
export const blockDanmaku = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("danmaku/block"), {
    data
  });
};

/** 恢复弹幕 */
export const restoreDanmaku = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("danmaku/restore"), {
    data
  });
};

/** 删除弹幕（批量，逻辑删除） */
export const deleteDanmaku = (data?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("danmaku/delete"), {
    data
  });
};

/** 清空某影片/剧集的全部弹幕 */
export const clearDanmaku = (params?: object) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("danmaku/clear"), {
    params
  });
};

/** 导入 B 站格式弹幕（.xml / .json） */
export const importDanmaku = (data: FormData) => {
  return http.request<WeiZiResult>("post", baseAdminUrlApi("danmaku/import"), {
    data,
    headers: { "Content-Type": "multipart/form-data" }
  });
};
