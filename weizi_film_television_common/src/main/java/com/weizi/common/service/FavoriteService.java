package com.weizi.common.service;

import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;

public interface FavoriteService {

    /** 切换收藏状态，返回 true 表示已收藏、false 表示已取消 */
    WeiZiResult toggle(String movieMd5, Long contentId, Long episodeId);

    /** 是否已收藏 */
    WeiZiResult check(String movieMd5);

    /** 我的收藏（分页） */
    WeiZiPageResult<?> page(Long pageNum, Long pageSize);

    /** 取消收藏 */
    WeiZiResult remove(String movieMd5);

    /** 收藏数量 */
    WeiZiResult count();
}
