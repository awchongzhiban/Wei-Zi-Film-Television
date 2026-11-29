package com.weizi.common.config.webSocket;

import com.alibaba.fastjson2.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class TranscodeWsPushService {

    private final Map<String, SessionMeta> sessions = new ConcurrentHashMap<>();

    public void register(WebSocketSession session, Long adminId, boolean canViewAll, String scope) {
        sessions.put(session.getId(), new SessionMeta(session, adminId, canViewAll, scope));
    }

    public void unregister(WebSocketSession session) {
        sessions.remove(session.getId());
    }

    public void publishProgress(Map<String, Object> progressData) {
        if (progressData == null || progressData.isEmpty()) {
            return;
        }
        Long targetAdminId = toLong(progressData.get("adminId"));
        String payload = JSONObject.toJSONString(Map.of(
                "type", "transcodeProgress",
                "data", progressData,
                "serverTime", System.currentTimeMillis()
        ));
        TextMessage message = new TextMessage(payload);

        for (SessionMeta meta : sessions.values()) {
            if (!meta.session.isOpen()) {
                continue;
            }
            if ("all".equalsIgnoreCase(meta.scope) && meta.canViewAll) {
                send(meta.session, message);
                continue;
            }
            if (targetAdminId != null && targetAdminId.equals(meta.adminId)) {
                send(meta.session, message);
            }
        }
    }

    private void send(WebSocketSession session, TextMessage message) {
        try {
            session.sendMessage(message);
        } catch (IOException e) {
            log.warn("推送转码进度失败, sessionId={}, err={}", session.getId(), e.getMessage());
        }
    }

    private Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }

    private record SessionMeta(WebSocketSession session, Long adminId, boolean canViewAll, String scope) {
    }
}

