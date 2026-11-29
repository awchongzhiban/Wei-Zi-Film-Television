package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class PlaySessionIssueParam implements Serializable {
    private String targetType;
    private Long targetId;
}

