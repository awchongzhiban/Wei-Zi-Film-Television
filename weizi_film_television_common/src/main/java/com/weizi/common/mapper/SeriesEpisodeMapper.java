package com.weizi.common.mapper;

import com.weizi.common.domain.po.SeriesEpisodePO;
import com.weizi.common.domain.vo.list.SeriesEpisodeVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SeriesEpisodeMapper extends BaseMapperX<SeriesEpisodePO> {
    int countEpisode(@Param("contentId") Long contentId,
                     @Param("seasonId") Long seasonId,
                     @Param("publishStatus") String publishStatus);

    List<SeriesEpisodeVO> selectEpisodePage(@Param("contentId") Long contentId,
                                            @Param("seasonId") Long seasonId,
                                            @Param("publishStatus") String publishStatus,
                                            @Param("pageNum") Long pageNum,
                                            @Param("pageSize") Long pageSize);

    int updateEpisodeReviewStatus(@Param("episodeId") Long episodeId,
                                  @Param("publishStatus") String publishStatus,
                                  @Param("latestReviewStatus") String latestReviewStatus);

    int deleteByContentId(@Param("contentId") Long contentId);

    List<Long> selectEpisodeIdByContentId(@Param("contentId") Long contentId);

    int updateSortOrder(@Param("episodeId") Long episodeId,
                        @Param("sortOrder") Integer sortOrder);

    List<Long> selectEpisodeIdsByScope(@Param("contentId") Long contentId,
                                       @Param("seasonId") Long seasonId);
}
