import request from "@/utils/request";

/** 评论项 */
export interface CommentItem {
  commentId: number;
  movieMd5: string;
  userId: number;
  nickname?: string;
  avatar?: string;
  parentId?: number | null;
  content: string;
  likeCount: number;
  replyCount: number;
  createTime: string;
  liked?: boolean;
  self?: boolean;
  /** 回复预览（列表接口附带） */
  replies?: CommentItem[];
}

/** 观看历史项 */
export interface HistoryItem {
  movieId: number;
  movieName: string;
  mainPoster: string;
  movieMd5: string;
  isVip: boolean;
  progressSeconds: number;
  durationSeconds: number;
  lastWatchTime: string;
  percent: number;
}

// ==================== 收藏 ====================

/** 切换收藏（已收藏则取消） */
export function toggleFavorite(
  movieMd5: string,
  contentId?: number,
  episodeId?: number
) {
  return request({
    url: "/interaction/favorite/toggle",
    method: "post",
    params: { movieMd5, contentId, episodeId }
  });
}

/** 是否已收藏 */
export function checkFavorite(movieMd5: string) {
  return request({
    url: "/interaction/favorite/check",
    method: "get",
    params: { movieMd5 }
  });
}

/** 我的收藏 */
export function getFavoriteList(params?: {
  pageNum?: number;
  pageSize?: number;
}) {
  return request({
    url: "/interaction/favorite/list",
    method: "get",
    params
  });
}

/** 取消收藏 */
export function removeFavorite(movieMd5: string) {
  return request({
    url: "/interaction/favorite/remove",
    method: "post",
    params: { movieMd5 }
  });
}

/** 收藏数量 */
export function getFavoriteCount() {
  return request({
    url: "/interaction/favorite/count",
    method: "get"
  });
}

// ==================== 观看历史 ====================

/** 上报观看进度 */
export function reportHistory(params: {
  movieMd5: string;
  progressSeconds: number;
  durationSeconds?: number;
  contentId?: number;
  episodeId?: number;
}) {
  return request({
    url: "/interaction/history/report",
    method: "post",
    params
  });
}

/** 查询我的观看进度 */
export function getHistoryProgress(movieMd5: string) {
  return request({
    url: "/interaction/history/progress",
    method: "get",
    params: { movieMd5 }
  });
}

/** 我的观看历史 */
export function getHistoryList(params?: {
  pageNum?: number;
  pageSize?: number;
}) {
  return request({
    url: "/interaction/history/list",
    method: "get",
    params
  });
}

/**
 * "继续观看"：最近观看但尚未看完的影片（含海报、片名、观看进度）。
 * 与 getHistoryList 的区别：这里的影片是"看了但没看完"的，用于首页续播。
 */
export function getContinueWatching(limit = 12) {
  return request({
    url: "/interaction/history/continue",
    method: "get",
    params: { limit }
  });
}

/** 删除单条历史 */
export function removeHistory(movieMd5: string) {
  return request({
    url: "/interaction/history/remove",
    method: "post",
    params: { movieMd5 }
  });
}

/** 清空历史 */
export function clearHistory() {
  return request({
    url: "/interaction/history/clear",
    method: "post"
  });
}

// ==================== 评论 ====================

/** 发表评论 */
export function sendComment(data: {
  movieMd5: string;
  content: string;
  parentId?: number;
  contentId?: number;
  episodeId?: number;
}) {
  return request({
    url: "/interaction/comment/send",
    method: "post",
    data
  });
}

/** 评论列表 */
export function getCommentList(params: {
  movieMd5: string;
  pageNum?: number;
  pageSize?: number;
}) {
  return request({
    url: "/interaction/comment/list",
    method: "get",
    params
  });
}

/** 回复列表 */
export function getCommentReplies(params: {
  parentId: number;
  pageNum?: number;
  pageSize?: number;
}) {
  return request({
    url: "/interaction/comment/replies",
    method: "get",
    params
  });
}

/** 点赞 / 取消点赞 */
export function likeComment(commentId: number) {
  return request({
    url: "/interaction/comment/like",
    method: "post",
    params: { commentId }
  });
}

/** 删除评论 */
export function deleteComment(commentId: number) {
  return request({
    url: "/interaction/comment/delete",
    method: "post",
    params: { commentId }
  });
}

/** 评论总数 */
export function getCommentCount(movieMd5: string) {
  return request({
    url: "/interaction/comment/count",
    method: "get",
    params: { movieMd5 }
  });
}
