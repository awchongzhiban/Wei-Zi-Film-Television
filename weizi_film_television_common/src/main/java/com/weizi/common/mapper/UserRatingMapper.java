package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.UserRatingPO;
import org.apache.ibatis.annotations.Param;

public interface UserRatingMapper extends BaseMapper<UserRatingPO> {

    /** 查询我的评分（按用户） */
    UserRatingPO selectMyRating(@Param("midHash") String midHash, @Param("movieMd5") String movieMd5);
}
