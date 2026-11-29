package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class ContentVO implements Serializable {
    private Long contentId;
    private String contentType;
    private String title;
    private String publishStatus;
    private String latestReviewStatus;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private Integer expectedEpisodeCount;
    private Boolean completed;
    private String remark;
    private Long creatorAdminId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
