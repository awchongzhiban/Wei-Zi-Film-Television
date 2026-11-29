package com.weizi.common.mapper;

import com.weizi.common.domain.po.PlaySessionPO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PlaySessionMapper extends BaseMapperX<PlaySessionPO> {
    PlaySessionPO selectByToken(@Param("sessionToken") String sessionToken);
}

