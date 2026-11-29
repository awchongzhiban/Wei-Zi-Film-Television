package com.weizi.common.mapper;

import com.weizi.common.domain.po.PlayPolicyPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PlayPolicyMapper extends BaseMapperX<PlayPolicyPO> {
    PlayPolicyPO selectByTarget(@Param("targetType") String targetType,
                                @Param("targetId") Long targetId);
}

