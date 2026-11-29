package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.CommentLikePO;
import org.apache.ibatis.annotations.Param;

public interface CommentLikeMapper extends BaseMapper<CommentLikePO> {

    /** 查询是否已点赞 */
    Integer existsLike(@Param("commentId") Long commentId, @Param("userId") Long userId);
}
