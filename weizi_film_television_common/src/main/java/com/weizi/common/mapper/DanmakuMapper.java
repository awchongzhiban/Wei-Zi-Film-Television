package com.weizi.common.mapper;

import com.weizi.common.domain.po.DanmakuPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface DanmakuMapper extends BaseMapperX<DanmakuPO> {

    /**
     * 按内容维度统计弹幕数（用于列表展示"弹幕数"）
     */
    Integer countByContent(@Param("contentId") Long contentId,
                           @Param("episodeId") Long episodeId,
                           @Param("movieMd5") String movieMd5);

    /**
     * 批量删除（按内容维度，用于清空某影片的全部弹幕）
     */
    int deleteByTarget(@Param("contentId") Long contentId,
                       @Param("episodeId") Long episodeId,
                       @Param("movieMd5") String movieMd5);

    /**
     * 批量插入（导入弹幕时性能关键，避免逐条 insert）
     */
    int insertBatch(@Param("list") List<DanmakuPO> list);
}
