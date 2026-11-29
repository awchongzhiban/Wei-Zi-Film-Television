package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class ContentMediaTrackParam implements Serializable {
    private Long trackId;
    private Long contentId;
    private Long episodeId;
    private String movieMd5;
    private String trackType;
    private String sourceType;
    private Integer trackIndex;
    private Long languageId;
    private String languageCode;
    private String trackLabel;
    private String originalName;
    private String customName;
    private Boolean isDefault;
    private Integer sort;
    private String fileName;
    private String fileUrl;
    private String status;
}
