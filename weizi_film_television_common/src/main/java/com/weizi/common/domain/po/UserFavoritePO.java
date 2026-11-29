package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户收藏。
 * 唯一键 uk_user_movie 保证同一用户不会重复收藏同一影片（重复点击视为取消收藏）。
 */
@Data
@TableName("user_favorite")
public class UserFavoritePO {

    @TableId(value = "favorite_id", type = IdType.AUTO)
    private Long favoriteId;

    private Long userId;

    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    private LocalDateTime createTime;
}
