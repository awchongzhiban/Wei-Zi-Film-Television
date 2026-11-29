package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.UserFavoritePO;
import org.apache.ibatis.annotations.Param;

public interface UserFavoriteMapper extends BaseMapper<UserFavoritePO> {

    /** 删除收藏（按用户+影片），返回影响行数 */
    int deleteByUserAndMovie(@Param("userId") Long userId, @Param("movieMd5") String movieMd5);
}
