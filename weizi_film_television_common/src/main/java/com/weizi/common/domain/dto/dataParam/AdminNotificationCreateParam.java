package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class AdminNotificationCreateParam implements Serializable {
    private String title;
    private String content;
    private String level;
    private String eventType;
    private String audienceScope;
    private String audienceValue;
    private Long targetAdminId;
    private String targetPath;
    private String targetQuery;
    private String relatedType;
    private String relatedId;
}

