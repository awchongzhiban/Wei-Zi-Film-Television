import request from "@/utils/request";

/** 评分汇总 */
export interface RatingSummary {
  avgScore: number;
  count: number;
}

/** 我的评分 */
export interface MyRating {
  score: number;
  updateTime?: string;
}

/** 提交评分（1~10），重复提交视为修改 */
export function submitRating(
  movieMd5: string,
  score: number,
  contentId?: number,
  episodeId?: number
) {
  return request({
    url: "/rating/submit",
    method: "post",
    params: { movieMd5, score, contentId, episodeId }
  });
}

/** 查询我的评分 */
export function getMyRating(movieMd5: string) {
  return request({
    url: "/rating/my",
    method: "get",
    params: { movieMd5 }
  });
}

/** 查询影片评分汇总 */
export function getRatingSummary(movieMd5: string) {
  return request({
    url: "/rating/summary",
    method: "get",
    params: { movieMd5 }
  });
}

/** 取消评分 */
export function cancelRating(movieMd5: string) {
  return request({
    url: "/rating/cancel",
    method: "post",
    params: { movieMd5 }
  });
}
