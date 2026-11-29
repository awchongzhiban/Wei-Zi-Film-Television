package com.weizi.common.domain.dto.dataParam;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class ContentParam implements Serializable {
    private Long contentId;
    private String contentType;
    private String title;
    private String titleCn;
    private String titleEn;
    private String titleAlias;
    private String originalTitle;
    private String subTitle;
    private String description;
    private Integer releaseYear;
    private Integer durationSeconds;
    private String region;
    private String language;
    private String sourceType;
    private String sourceRef;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String maxSourceResolution;
    private String mainPosterUrl;
    private String trailerUrl;
    private String posterGalleryJson;
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime expectedOnlineTime;
    private Integer expectedEpisodeCount;
    private Boolean completed;
    private String remark;
    private List<String> uploadedMovieMd5List;
}
