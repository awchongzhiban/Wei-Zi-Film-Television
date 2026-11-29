package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class SeriesEpisodeVO implements Serializable {
    private Long episodeId;
    private Long contentId;
    private Long seasonId;
    private Integer episodeNo;
    private Integer sortOrder;
    private String episodeTitle;
    private String publishStatus;
    private String latestReviewStatus;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
