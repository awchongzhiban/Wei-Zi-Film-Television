package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class ReviewBatchSubmitParam implements Serializable {
    private String targetType;
    private List<Long> targetIdList;
    private Long contentId;
    private Long seasonId;
    private String submitRemark;
    private String reviewScope;
}
