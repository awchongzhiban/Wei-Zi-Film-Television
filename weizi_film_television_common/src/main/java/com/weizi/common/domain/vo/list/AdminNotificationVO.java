package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class AdminNotificationVO implements Serializable {
    private Long notificationId;
    private String title;
    private String content;
    private String level;
    private String eventType;
    private String audienceScope;
    private String targetPath;
    private String targetQuery;
    private String relatedType;
    private String relatedId;
    private Boolean isRead;
    private LocalDateTime readTime;
    private LocalDateTime createTime;
}

