package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class ReviewSubmitParam implements Serializable {
    private String targetType;
    private Long targetId;
    private String submitRemark;
    private String reviewScope;
}
