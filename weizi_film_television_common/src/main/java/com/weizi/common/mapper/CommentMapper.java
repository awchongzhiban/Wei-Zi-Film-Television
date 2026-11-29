package com.weizi.common.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.weizi.common.domain.po.CommentPO;
import org.apache.ibatis.annotations.Param;

public interface CommentMapper extends BaseMapper<CommentPO> {

    /** 查询某影片下某条评论的回复数（用于回填 reply_count） */
    Integer countReplies(@Param("parentId") Long parentId);
}
