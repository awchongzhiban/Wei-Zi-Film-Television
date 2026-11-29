package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论点赞。联合主键 (comment_id, user_id) 天然防止重复点赞。
 *
 * <p><b>注意：</b>本表为联合主键，MyBatis-Plus 仅支持单列 @TableId，此处声明 comment_id
 * 仅为消除启动期 "Not found @TableId" 告警。<b>严禁调用 selectById / updateById /
 * deleteById 等 xxById 方法</b>——它们只会按 comment_id 单条件匹配，会误伤同一评论下
 * 其他用户的点赞记录。请一律使用 LambdaQueryWrapper 按 (comment_id, user_id) 双条件操作。
 */
@Data
@TableName("comment_like")
public class CommentLikePO {

    /** 联合主键之一：评论ID。仅用于消除 MP 告警，禁止基于它调用 xxById 方法。 */
    @TableId(value = "comment_id", type = IdType.INPUT)
    private Long commentId;

    /** 联合主键之一：用户ID */
    private Long userId;

    private LocalDateTime createTime;
}
