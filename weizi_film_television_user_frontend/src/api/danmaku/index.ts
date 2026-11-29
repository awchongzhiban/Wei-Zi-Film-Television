import request from '@/utils/request'

/**
 * 弹幕接口。
 * 返回字段命名对齐 B 站弹幕 JSON 格式（progress/mode/fontsize/color/midHash/ctime/pool），
 * 便于后续对接第三方弹幕工具或导入导出。
 */

/** 弹幕项（B站兼容字段命名） */
export interface DanmakuItem {
  id: number
  idStr: string
  /** 出现在视频中的时间点（毫秒） */
  progress: number
  /** 模式：1滚动 2底部 3顶部 4逆向 */
  mode: number
  /** 字号：18/25/36 */
  fontsize: number
  /** 颜色（十进制 RGB） */
  color: number
  midHash: string
  content: string
  /** 发送时间戳（秒） */
  ctime: number
  pool: number
  weight: number
  attr: number
  likeCount: number
  liked?: boolean
  self?: boolean
}

/** 弹幕定位参数：内容ID 与 movieMd5 至少提供一个 */
export interface DanmakuTarget {
  contentId?: number | null
  episodeId?: number | null
  movieMd5?: string
}

export interface SendDanmakuParams extends DanmakuTarget {
  content: string
  /** 出现时间点（毫秒） */
  videoTime: number
  /** 1滚动 2底部 3顶部 4逆向 */
  mode?: number
  /** 18 小 / 25 标准 / 36 大 */
  fontSize?: number
  /** 十进制 RGB，如 16777215 白色 */
  color?: number
  pool?: number
}

/** 拉取弹幕列表 */
export function getDanmakuList(params: DanmakuTarget & { limit?: number }) {
  return request({
    url: '/danmaku/list',
    method: 'get',
    params
  })
}

/** 弹幕总数 */
export function getDanmakuCount(params: DanmakuTarget) {
  return request({
    url: '/danmaku/count',
    method: 'get',
    params
  })
}

/** 发送弹幕 */
export function sendDanmaku(data: SendDanmakuParams) {
  return request({
    url: '/danmaku/send',
    method: 'post',
    data
  })
}

/** 点赞 / 取消点赞（返回 data 为 true 表示已点赞） */
export function likeDanmaku(danmakuId: number) {
  return request({
    url: '/danmaku/like',
    method: 'post',
    params: { danmakuId }
  })
}

/** 删除自己发送的弹幕 */
export function deleteDanmaku(danmakuId: number) {
  return request({
    url: '/danmaku/delete',
    method: 'post',
    params: { danmakuId }
  })
}

/** 举报弹幕 */
export function reportDanmaku(danmakuId: number, reason?: string) {
  return request({
    url: '/danmaku/report',
    method: 'post',
    params: { danmakuId, reason }
  })
}

// ==================== B站弹幕自动导入 ====================

/** B站视频分P信息 */
export interface BiliPage {
  page: number
  part: string
  cid: number
  duration: number
}

/** B站视频预览信息（导入前确认用） */
export interface BiliVideoInfo {
  bvid: string
  title: string
  pic: string
  duration: number
  pages: BiliPage[]
  defaultPage: number
}

/**
 * 预览B站视频信息。
 * @param bv BV号或完整链接（可含 ?p=N 指定分P）
 */
export function searchBiliVideo(bv: string) {
  return request({
    url: '/danmaku/bilibili/search',
    method: 'get',
    params: { bv }
  })
}

/**
 * 从B站拉取弹幕并导入到指定影片。
 * @param offsetMs 时间轴偏移（毫秒）。正数=弹幕延后，负数=提前。
 *                 B站版本与本地片源片头不一致时用来校准。
 * @param replace  true 时先删除此前导入的B站弹幕再写入（校准后重导，不会越导越多）
 */
export function importBiliDanmaku(params: {
  bv: string
  page?: number
  contentId?: number | null
  episodeId?: number | null
  movieMd5?: string
  offsetMs?: number
  replace?: boolean
}) {
  return request({
    url: '/danmaku/bilibili/import',
    method: 'post',
    params
  })
}
