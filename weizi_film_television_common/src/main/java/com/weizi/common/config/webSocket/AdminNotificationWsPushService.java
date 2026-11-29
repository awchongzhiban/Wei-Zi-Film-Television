package com.weizi.common.config.webSocket;

import com.alibaba.fastjson2.JSONObject;
import com.weizi.common.domain.vo.list.AdminNotificationVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Component
public class AdminNotificationWsPushService {

    private final Map<String, SessionMeta> sessions = new ConcurrentHashMap<>();

    public void register(WebSocketSession session, Long adminId, Set<String> perms) {
        sessions.put(session.getId(), new SessionMeta(session, adminId, perms));
    }

    public void unregister(WebSocketSession session) {
        sessions.remove(session.getId());
    }

    public void publish(AdminNotificationVO data, Long targetAdminId, String audienceScope, String audienceValue) {
        if (data == null) {
            return;
        }
        String payload = JSONObject.toJSONString(Map.of(
                "type", "adminNotification",
                "data", data,
                "serverTime", System.currentTimeMillis()
        ));
        TextMessage message = new TextMessage(payload);

        for (SessionMeta meta : sessions.values()) {
            if (!meta.session.isOpen()) {
                continue;
            }
            if (match(meta, targetAdminId, audienceScope, audienceValue)) {
                send(meta.session, message);
            }
        }
    }

    private boolean match(SessionMeta meta, Long targetAdminId, String audienceScope, String audienceValue) {
        String scope = audienceScope == null ? "SELF" : audienceScope.toUpperCase();
        if ("ALL".equals(scope)) {
            return true;
        }
        if ("SELF".equals(scope)) {
            return targetAdminId != null && targetAdminId.equals(meta.adminId);
        }
        if ("PERM".equals(scope)) {
            return audienceValue != null && meta.perms.contains(audienceValue);
        }
        return false;
    }

    private void send(WebSocketSession session, TextMessage message) {
        try {
            session.sendMessage(message);
        } catch (IOException e) {
            log.warn("推送管理员通知失败, sessionId={}, err={}", session.getId(), e.getMessage());
        }
    }

    private record SessionMeta(WebSocketSession session, Long adminId, Set<String> perms) {
    }
}

