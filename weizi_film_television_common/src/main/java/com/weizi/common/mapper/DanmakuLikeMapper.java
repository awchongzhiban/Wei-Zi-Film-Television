package com.weizi.common.mapper;

import com.weizi.common.domain.po.DanmakuLikePO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface DanmakuLikeMapper extends BaseMapperX<DanmakuLikePO> {

    /**
     * 查询用户是否已点赞某条弹幕（以 midHash 为用户标识）
     */
    Integer existsLike(@Param("danmakuId") Long danmakuId, @Param("midHash") String midHash);
}
