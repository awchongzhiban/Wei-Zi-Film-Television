package com.weizi.common.service;

import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;

public interface WatchHistoryService {

    /**
     * 上报观看进度。
     * 同一影片只保留一条记录（唯一键），重复上报仅更新进度与最后观看时间。
     */
    WeiZiResult report(String movieMd5, Integer progressSeconds, Integer durationSeconds,
                       Long contentId, Long episodeId);

    /** 查询我在某影片的观看进度（用于"继续观看"） */
    WeiZiResult progress(String movieMd5);

    /** 我的观看历史（按最后观看时间倒序） */
    WeiZiPageResult<?> page(Long pageNum, Long pageSize);

    /**
     * "继续观看"：最近观看但<b>尚未看完</b>的影片（首页续播用）。
     *
     * <p>与 page() 的区别：page() 是完整历史（含已看完的），
     * 而首页"继续观看"如果混入看完的片，家人每次进来看到的都是已经看过的，没有续播价值。
     *
     * @param limit 最多返回条数
     */
    WeiZiResult continueWatching(Integer limit);

    /** 删除单条历史 */
    WeiZiResult remove(String movieMd5);

    /** 清空全部历史 */
    WeiZiResult clear();
}
