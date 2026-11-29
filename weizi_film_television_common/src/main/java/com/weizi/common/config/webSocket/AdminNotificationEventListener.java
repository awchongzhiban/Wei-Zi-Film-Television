package com.weizi.common.config.webSocket;

import com.weizi.common.event.AdminNotificationEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AdminNotificationEventListener {

    private final AdminNotificationWsPushService adminNotificationWsPushService;

    public AdminNotificationEventListener(AdminNotificationWsPushService adminNotificationWsPushService) {
        this.adminNotificationWsPushService = adminNotificationWsPushService;
    }

    @EventListener
    public void onAdminNotificationEvent(AdminNotificationEvent event) {
        adminNotificationWsPushService.publish(
                event.getNotification(),
                event.getTargetAdminId(),
                event.getAudienceScope(),
                event.getAudienceValue()
        );
    }
}

