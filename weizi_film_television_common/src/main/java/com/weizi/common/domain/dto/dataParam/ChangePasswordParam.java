package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 修改密码参数。
 *
 * <p>长度规则与注册保持一致（6~20 位）：注册时限制 6~20，若改密时放宽，
 * 用户可能设一个注册时根本不允许的密码，造成前后口径不一致。
 */
@Data
public class ChangePasswordParam implements Serializable {

    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 20, message = "新密码长度需6~20位")
    private String newPassword;

    /** 确认新密码：避免手滑打错后自己也不知道新密码是什么 */
    @NotBlank(message = "请再次输入新密码")
    private String confirmPassword;
}
