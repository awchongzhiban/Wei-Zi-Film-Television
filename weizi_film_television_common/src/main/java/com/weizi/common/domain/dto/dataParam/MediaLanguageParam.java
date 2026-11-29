package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class MediaLanguageParam implements Serializable {
    private Long languageId;
    private String languageCode;
    private String languageName;
    private String languageNativeName;
    private Integer sort;
    private Boolean enabled;
}

