package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class UserRegisterParam implements Serializable {

    /** 登录名：4~20 位字母/数字/下划线，首位必须为字母 */
    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[a-zA-Z][a-zA-Z0-9_]{3,19}$", message = "用户名需4~20位字母/数字/下划线，且以字母开头")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码长度需6~20位")
    private String password;

    /** 昵称，留空则默认使用用户名 */
    @Size(max = 20, message = "昵称不能超过20个字符")
    private String nickname;

    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;
}
