import axios, { AxiosInstance, AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'

// 后端根地址（HLS 分片、播放选项、上传接口均在此）
export const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:9090'

/**
 * 直连后端的 axios 实例。响应拦截器把 axios 的 response 解包为业务体
 * { code, msg, data }，方便页面按 res.code / res.data 直接使用。
 * 注意：与 @/utils/request 的契约不同（request 返回完整 response），
 * 本实例刻意解包，以贴合播放器组件既有的 res.code / res.data 用法。
 */
const adminHttp: AxiosInstance = axios.create({
  baseURL: API_BASE,
  timeout: 60000,
  headers: { 'Content-Type': 'application/json;charset=utf-8' }
})

adminHttp.interceptors.request.use((config) => {
  const token = localStorage.getItem('weiziUserToken')
  if (token) {
    config.headers['Weizi-User-Authorization'] = token
  }
  return config
})

adminHttp.interceptors.response.use((response: AxiosResponse) => {
  const body = response.data
  if (body && body.code != null && body.code !== 200) {
    if (body.code === 401 || body.code === 403) {
      ElMessage.error(body.msg || '请先登录')
    }
  }
  return body
}, (error) => {
  return Promise.reject(error)
})

export interface ContentMediaTrack {
  id: number
  language?: string
  name?: string
  isDefault?: boolean
}

export interface ContentPlaybackOption {
  playable: boolean
  reason?: string
  movieMd5List: string[]
  audioTracks: any[]
  subtitleTracks: ContentMediaTrack[]
}

/** 按 movieMd5 获取播放能力（字幕/音轨/可播放状态） */
export async function getPlaybackOptions(movieMd5: string): Promise<any> {
  return adminHttp.get(`/user/media/playback/options?movieMd5=${encodeURIComponent(movieMd5)}`)
}

/** 影片详情（按 movieId，兼容旧入口） */
export async function getMovieDetail(movieId: number): Promise<any> {
  return adminHttp.get(`/admin/movie/getDetail`, { params: { movieId } })
}

/**
 * 影片详情（按 movieMd5）——详情页首选入口。
 *
 * 详情页与播放页的路由参数都是 movieMd5；若依赖来源页用 ?id= 透传 movieId，
 * 从播放页"返回"时该参数会丢失，导致详情页拿不到海报集/类型/简介。
 * 该接口以 movieMd5 直接查询，从任何入口进入都能拿到完整元数据。
 */
export async function getMovieDetailByMd5(movieMd5: string): Promise<any> {
  return adminHttp.get(`/user/movie/detail`, { params: { movieMd5 } })
}

/**
 * 影片搜索：按影片名 / 演员名模糊匹配。
 * keyword 传空串表示"列出全部可播放影片"。
 * 注意：后端只返回已转码完成（可播放）的影片，避免搜到点进去播不了的片。
 */
export async function searchMovies(
  keyword: string,
  pageNum = 1,
  pageSize = 30
): Promise<any> {
  return adminHttp.get(`/user/movie/search`, {
    params: { keyword, pageNum, pageSize }
  })
}

/** 影片类型列表（后端只返回确实有可播放影片的类型） */
export async function getMovieGenres(): Promise<any> {
  return adminHttp.get(`/user/movie/genres`)
}

/** 相似影片（详情页"相关推荐"） */
export async function getSimilarMovies(
  movieMd5: string,
  limit = 12
): Promise<any> {
  return adminHttp.get(`/user/movie/similar`, {
    params: { movieMd5, limit }
  })
}

/** 用户上传视频（落盘到 F 盘模拟服务器存储点） */
export async function uploadUserVideo(formData: FormData, onProgress?: (percent: number) => void): Promise<any> {
  const token = localStorage.getItem('weiziUserToken')
  return axios.post(`${API_BASE}/user/upload/file`, formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
      ...(token ? { 'Weizi-User-Authorization': token } : {})
    },
    timeout: 600000,
    onUploadProgress: (e) => {
      if (onProgress && e.total) {
        onProgress(Math.round((e.loaded / e.total) * 100))
      }
    }
  }).then((r: AxiosResponse) => r.data)
}

/** 查询当前用户的投稿清单 */
export async function listUserUploads(userUuid: string): Promise<any> {
  return adminHttp.get(`/user/upload/list`, { params: { userUuid } })
}
