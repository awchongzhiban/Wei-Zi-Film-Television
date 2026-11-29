package com.weizi.common.config.webSocket;

import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;

@Slf4j
@Component
public class AdminNotificationWsHandler extends TextWebSocketHandler {

    private final AdminNotificationWsPushService adminNotificationWsPushService;

    public AdminNotificationWsHandler(AdminNotificationWsPushService adminNotificationWsPushService) {
        this.adminNotificationWsPushService = adminNotificationWsPushService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long adminId = (Long) session.getAttributes().get("adminId");
        Set<String> perms = (Set<String>) session.getAttributes().getOrDefault("perms", Set.of());
        adminNotificationWsPushService.register(session, adminId, perms);
        session.sendMessage(new TextMessage(JSONObject.toJSONString(Map.of(
                "type", "connected",
                "adminId", adminId,
                "serverTime", System.currentTimeMillis()
        ))));
    }

    @Override
    public void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) throws Exception {
        if ("ping".equalsIgnoreCase(message.getPayload())) {
            session.sendMessage(new TextMessage("pong"));
        }
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        adminNotificationWsPushService.unregister(session);
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) {
        log.warn("管理员通知WS传输异常, sessionId={}, err={}", session.getId(), exception.getMessage());
        adminNotificationWsPushService.unregister(session);
    }
}

