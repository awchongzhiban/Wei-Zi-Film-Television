package com.weizi.common.domain.vo.transcode;

import com.weizi.common.domain.enums.TranscodeTaskStatusEnum;
import lombok.Data;

@Data
public class TranscodeTaskVO {
    private String movieMd5;
    private String objectName;
    private Long adminId;
    private Integer priority;
    private TranscodeTaskStatusEnum status;
    private Integer progress;
    private String message;
    private Long createTime;
    private Long updateTime;
    private Double processedSeconds;
    private Double totalSeconds;
    private Double etaSeconds;
    private Boolean isPlayer;
}
