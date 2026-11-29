package com.weizi.common.mapper;

import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.vo.list.ContentVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ContentMapper extends BaseMapperX<ContentPO> {
    int countContent(@Param("contentType") String contentType,
                     @Param("title") String title,
                     @Param("publishStatus") String publishStatus);

    List<ContentVO> selectContentPage(@Param("contentType") String contentType,
                                      @Param("title") String title,
                                      @Param("publishStatus") String publishStatus,
                                      @Param("pageNum") Long pageNum,
                                      @Param("pageSize") Long pageSize);

    int updateContentReviewStatus(@Param("contentId") Long contentId,
                                  @Param("publishStatus") String publishStatus,
                                  @Param("latestReviewStatus") String latestReviewStatus);
}
