package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class UpdateProfileParam implements Serializable {

    @Size(max = 20, message = "昵称不能超过20个字符")
    private String nickname;

    private String avatar;
}
