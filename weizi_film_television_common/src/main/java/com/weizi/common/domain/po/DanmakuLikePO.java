package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 弹幕点赞记录表。
 * 用于防止同一用户重复点赞，并支持取消点赞。
 * 唯一约束：uk_danmaku_user (danmaku_id, user_id)
 */
@Data
@TableName("danmaku_like")
public class DanmakuLikePO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 弹幕ID */
    private Long danmakuId;

    /** 点赞用户ID（真实用户体系上线后使用，当前可空） */
    private Long userId;

    /**
     * 点赞者标识，与 danmaku.mid_hash 同体系。
     * 登录用户为 uuid 哈希，匿名用户为 IP+UA 哈希。
     * 当前 C 端尚未建立真实用户体系，去重以本字段为准。
     */
    private String midHash;

    private LocalDateTime createTime;
}
