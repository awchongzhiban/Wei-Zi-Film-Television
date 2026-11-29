package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class ReviewRemindParam implements Serializable {
    private Long reviewId;
    private String remindRemark;
}

