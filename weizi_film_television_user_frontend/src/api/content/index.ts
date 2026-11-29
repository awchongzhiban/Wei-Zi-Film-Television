import axios from "axios";

// 与 movie 详情接口共用同一套鉴权（前台访客 token），baseURL 指向后端根地址（无 /user 前缀）
const API_BASE = (import.meta.env.VUE_APP_API_BASE || "http://localhost:9090").replace(/\/$/, "");

const adminHttp = axios.create({
  baseURL: API_BASE,
  timeout: 60000
});

// 前台访客 token（key 与 movie/index.ts 保持一致）
const USER_TOKEN_KEY = "weiziUserToken";
adminHttp.interceptors.request.use((cfg) => {
  const token = localStorage.getItem(USER_TOKEN_KEY) || sessionStorage.getItem(USER_TOKEN_KEY) || "";
  if (token) {
    cfg.headers = cfg.headers || {};
    (cfg.headers as Record<string, string>).token = token;
  }
  return cfg;
});

// 解包响应：直接返回 data（业务实体）
adminHttp.interceptors.response.use(
  (res) => {
    const data = res.data;
    if (data && data.code !== undefined && data.code !== 200) {
      return Promise.reject(new Error(data.message || "请求失败"));
    }
    return data && data.data !== undefined ? data.data : data;
  },
  (err) => Promise.reject(err)
);

export function getContentList(params: { pageNum?: number; pageSize?: number; contentType?: string }) {
  return adminHttp.get("/admin/content/frontend/list", { params });
}

export function getContentDetail(contentId: number | string) {
  return adminHttp.get("/admin/content/getDetail", { params: { contentId } });
}

export function getEpisodeList(params: { contentId: number | string; pageNum?: number; pageSize?: number }) {
  return adminHttp.get("/admin/content/episode/list", { params });
}

export function getEpisodeDetail(episodeId: number | string) {
  return adminHttp.get("/admin/content/episode/getDetail", { params: { episodeId } });
}

export default {
  getContentList,
  getContentDetail,
  getEpisodeList,
  getEpisodeDetail
};
