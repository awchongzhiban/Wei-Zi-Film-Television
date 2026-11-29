package com.weizi.common.domain.vo;

import lombok.Data;

import java.io.Serializable;

/**
 * 前台登录用户信息（存入 Redis，JWT 中只放 token 引用）。
 */
@Data
public class LoginUserVO implements Serializable {

    private Long userId;

    private String username;

    private String nickname;

    private String avatar;

    private Boolean isVip;

    /** 登录凭证标识，同时作为 Redis key 的一部分 */
    private String token;

    /** 登录时间戳，用于续期判断 */
    private Long loginTime;

    /** 最后访问时间戳，用于滑动续期 */
    private Long expireTime;
}
