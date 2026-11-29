package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.CommentSendParam;
import com.weizi.common.response.WeiZiResult;

public interface CommentService {

    /** 发表评论（parentId 非空表示回复某条评论） */
    WeiZiResult send(CommentSendParam param);

    /** 评论列表（含每条评论的回复预览） */
    WeiZiResult list(String movieMd5, Long pageNum, Long pageSize);

    /** 某条评论的回复列表 */
    WeiZiResult replies(Long parentId, Long pageNum, Long pageSize);

    /** 点赞 / 取消点赞 */
    WeiZiResult like(Long commentId);

    /** 删除自己的评论 */
    WeiZiResult delete(Long commentId);

    /** 评论总数 */
    WeiZiResult count(String movieMd5);
}
