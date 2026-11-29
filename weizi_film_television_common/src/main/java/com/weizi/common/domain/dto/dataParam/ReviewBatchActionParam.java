package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class ReviewBatchActionParam implements Serializable {
    private List<Long> reviewIdList;
    private String reviewRemark;
}

