package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论。支持一级评论与楼中楼回复（parent_id 指向父评论）。
 * status：1-正常，2-已屏蔽，3-已删除（逻辑删除，避免楼层错乱）。
 */
@Data
@TableName("comment")
public class CommentPO {

    @TableId(value = "comment_id", type = IdType.AUTO)
    private Long commentId;

    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    private Long userId;

    /** 父评论 ID，一级评论为 null */
    private Long parentId;

    private String content;

    private Integer likeCount;

    private Integer replyCount;

    /** 1-正常，2-已屏蔽，3-已删除 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
