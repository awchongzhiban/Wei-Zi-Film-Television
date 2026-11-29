package com.weizi.common.service;

import com.weizi.common.response.WeiZiResult;

public interface RatingService {

    /**
     * 提交评分（1~10 分）。
     * 同一用户重复提交视为修改；写入明细后回写影片聚合字段。
     */
    WeiZiResult rate(String movieMd5, Integer score, Long contentId, Long episodeId);

    /** 查询我的评分（未评分返回 null） */
    WeiZiResult myRating(String movieMd5);

    /** 查询影片评分汇总（平均分与评分人数） */
    WeiZiResult summary(String movieMd5);

    /** 取消评分 */
    WeiZiResult cancel(String movieMd5);
}
