package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 前台用户（C 端会员）。
 * <p>
 * 与后台管理员 admin 完全独立：admin 走后台 RBAC 权限体系，
 * user 只用于前台登录、收藏、观看历史、评论、评分等业务。
 */
@Data
@TableName("user")
public class UserPO {

    @TableId(value = "user_id", type = IdType.AUTO)
    private Long userId;

    /** 登录名（唯一） */
    private String username;

    /** 手机号（唯一，可空） */
    private String phone;

    /** 密码（BCrypt 哈希，永不明文存储） */
    private String password;

    /** 昵称 */
    private String nickname;

    /** 头像 URL */
    private String avatar;

    /** 是否 VIP：1-是，0-否 */
    private Boolean isVip;

    /** 状态：1-正常，0-禁用 */
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
