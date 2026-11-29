package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class SeriesEpisodeParam implements Serializable {
    private Long episodeId;
    private Long contentId;
    private Long seasonId;
    private Integer episodeNo;
    private Integer sortOrder;
    private String episodeTitle;
    private String episodeDesc;
    private Integer durationSeconds;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String maxSourceResolution;
    private String remark;
    private java.util.List<String> uploadedMovieMd5List;
}
