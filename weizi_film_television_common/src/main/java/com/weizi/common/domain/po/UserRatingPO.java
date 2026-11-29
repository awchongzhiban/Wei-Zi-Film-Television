package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户评分。
 * <p>
 * 同一用户对同一影片只保留一条记录（唯一键 uk_user_target），重复提交视为修改评分。
 * mid_hash 供匿名用户兜底（与弹幕同体系），user_id 用于登录后绑定真实账号。
 */
@Data
@TableName("user_rating")
public class UserRatingPO {

    @TableId(value = "rating_id", type = IdType.AUTO)
    private Long ratingId;

    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    private String midHash;

    private Long userId;

    /** 评分 1~10 */
    private Integer score;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
