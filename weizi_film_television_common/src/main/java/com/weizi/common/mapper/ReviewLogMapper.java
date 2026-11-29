package com.weizi.common.mapper;

import com.weizi.common.domain.po.ReviewLogPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ReviewLogMapper extends BaseMapperX<ReviewLogPO> {
    int deleteByReviewIds(@Param("reviewIdList") List<Long> reviewIdList);
}
