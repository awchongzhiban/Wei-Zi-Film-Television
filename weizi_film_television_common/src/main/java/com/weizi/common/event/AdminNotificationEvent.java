package com.weizi.common.event;

import com.weizi.common.domain.vo.list.AdminNotificationVO;
import lombok.Getter;
import org.springframework.context.ApplicationEvent;

@Getter
public class AdminNotificationEvent extends ApplicationEvent {

    private final AdminNotificationVO notification;
    private final Long targetAdminId;
    private final String audienceScope;
    private final String audienceValue;

    public AdminNotificationEvent(
            Object source,
            AdminNotificationVO notification,
            Long targetAdminId,
            String audienceScope,
            String audienceValue
    ) {
        super(source);
        this.notification = notification;
        this.targetAdminId = targetAdminId;
        this.audienceScope = audienceScope;
        this.audienceValue = audienceValue;
    }
}

