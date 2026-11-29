package com.weizi.common.domain.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class ExtractedSubtitleDTO implements Serializable {
    private Integer streamIndex;
    private String languageCode;
    private String trackLabel;
    private String objectName;
}
