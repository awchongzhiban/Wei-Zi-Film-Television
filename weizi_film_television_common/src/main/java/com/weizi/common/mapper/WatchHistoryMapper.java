package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.WatchHistoryPO;
import org.apache.ibatis.annotations.Param;

public interface WatchHistoryMapper extends BaseMapper<WatchHistoryPO> {

    /** 按用户+影片查询历史（用于更新进度） */
    WatchHistoryPO selectByUserAndMovie(@Param("userId") Long userId, @Param("movieMd5") String movieMd5);

    /** 删除单条历史 */
    int deleteByUserAndMovie(@Param("userId") Long userId, @Param("movieMd5") String movieMd5);

    /** 清空某用户的全部历史 */
    int deleteByUser(@Param("userId") Long userId);
}
