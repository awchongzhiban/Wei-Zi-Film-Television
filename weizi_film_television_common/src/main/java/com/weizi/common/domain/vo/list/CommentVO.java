package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 评论视图对象。
 * replies 仅在列表接口中附带少量预览，完整回复通过 replies 接口拉取。
 */
@Data
public class CommentVO {

    private Long commentId;

    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    private Long userId;

    /** 作者昵称（批量查询填充） */
    private String nickname;

    /** 作者头像 */
    private String avatar;

    /** 父评论 ID，一级评论为 null */
    private Long parentId;

    private String content;

    private Integer likeCount;

    private Integer replyCount;

    private LocalDateTime createTime;

    /** 当前用户是否已点赞 */
    private Boolean liked;

    /** 是否为当前用户发表的评论 */
    private Boolean self;

    /** 回复预览（一级评论列表接口返回） */
    private List<CommentVO> replies;
}
