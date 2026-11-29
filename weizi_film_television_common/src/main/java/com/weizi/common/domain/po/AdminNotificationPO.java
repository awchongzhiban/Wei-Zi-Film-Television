package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("admin_notification")
public class AdminNotificationPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long notificationId;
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
    private Boolean isRead;
    private LocalDateTime readTime;
    private Long creatorAdminId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

