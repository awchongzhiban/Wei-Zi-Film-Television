package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.io.Serializable;

@Data
public class UserLoginParam implements Serializable {

    /** 登录名或手机号 */
    @NotBlank(message = "请输入用户名或手机号")
    private String account;

    @NotBlank(message = "请输入密码")
    private String password;
}
