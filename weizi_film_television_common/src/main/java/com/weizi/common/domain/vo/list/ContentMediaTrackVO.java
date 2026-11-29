package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;

@Data
public class ContentMediaTrackVO implements Serializable {
    private Long trackId;
    private Long contentId;
    private Long episodeId;
    private String movieMd5;
    private String trackType;
    private String sourceType;
    private Integer trackIndex;
    private Long languageId;
    private String languageCode;
    private String languageName;
    private String trackLabel;
    private String originalName;
    private String customName;
    private String displayName;
    private Boolean isDefault;
    private Integer sort;
    private String fileName;
    private String fileUrl;
    private String status;
}
