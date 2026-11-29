package com.weizi.common.config.webSocket;

import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.lang.NonNull;

import java.util.Map;

@Slf4j
@Component
public class TranscodeWsHandler extends TextWebSocketHandler {

    private final TranscodeWsPushService transcodeWsPushService;

    public TranscodeWsHandler(TranscodeWsPushService transcodeWsPushService) {
        this.transcodeWsPushService = transcodeWsPushService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Long adminId = (Long) session.getAttributes().get("adminId");
        boolean canViewAll = Boolean.TRUE.equals(session.getAttributes().get("canViewAll"));
        String scope = String.valueOf(session.getAttributes().getOrDefault("scope", "mine"));
        transcodeWsPushService.register(session, adminId, canViewAll, scope);
        session.sendMessage(new TextMessage(JSONObject.toJSONString(Map.of(
                "type", "connected",
                "scope", scope,
                "adminId", adminId,
                "serverTime", System.currentTimeMillis()
        ))));
    }

    @Override
    public void handleTextMessage(@NonNull WebSocketSession session, @NonNull TextMessage message) throws Exception {
        // 保留心跳入口，客户端可发送ping
        if ("ping".equalsIgnoreCase(message.getPayload())) {
            session.sendMessage(new TextMessage("pong"));
        }
    }

    @Override
    public void afterConnectionClosed(@NonNull WebSocketSession session, @NonNull CloseStatus status) {
        transcodeWsPushService.unregister(session);
    }

    @Override
    public void handleTransportError(@NonNull WebSocketSession session, @NonNull Throwable exception) {
        log.warn("转码WS传输异常, sessionId={}, err={}", session.getId(), exception.getMessage());
        transcodeWsPushService.unregister(session);
    }
}
