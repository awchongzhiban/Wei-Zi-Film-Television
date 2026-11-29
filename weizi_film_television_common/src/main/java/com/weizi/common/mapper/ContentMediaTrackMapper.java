package com.weizi.common.mapper;

import com.weizi.common.domain.po.ContentMediaTrackPO;
import com.weizi.common.domain.vo.list.ContentMediaTrackVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ContentMediaTrackMapper extends BaseMapperX<ContentMediaTrackPO> {
    List<ContentMediaTrackVO> selectTrackList(@Param("contentId") Long contentId,
                                              @Param("episodeId") Long episodeId,
                                              @Param("trackType") String trackType);

    int deleteByOwner(@Param("contentId") Long contentId,
                      @Param("episodeId") Long episodeId);

    List<String> selectMovieMd5ByContentId(@Param("contentId") Long contentId);
}
