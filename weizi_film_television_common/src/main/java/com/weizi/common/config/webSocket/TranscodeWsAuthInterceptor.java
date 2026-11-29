package com.weizi.common.config.webSocket;

import com.weizi.common.domain.vo.LoginAdminVO;
import com.weizi.common.utils.JwtUtils;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import java.util.Map;

@Component
public class TranscodeWsAuthInterceptor implements HandshakeInterceptor {

    private final JwtUtils jwtUtils;

    public TranscodeWsAuthInterceptor(JwtUtils jwtUtils) {
        this.jwtUtils = jwtUtils;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes
    ) {
        if (!(request instanceof ServletServerHttpRequest servletRequest)) {
            return false;
        }
        String token = servletRequest.getServletRequest().getParameter("token");
        String scope = servletRequest.getServletRequest().getParameter("scope");
        if (token == null || token.isBlank()) {
            return false;
        }
        LoginAdminVO loginAdminVO;
        try {
            loginAdminVO = jwtUtils.getLoginAdminVOAndCheckToken(token);
        } catch (Exception e) {
            return false;
        }
        if (loginAdminVO == null || loginAdminVO.getId() == null) {
            return false;
        }
        boolean canViewAll = loginAdminVO.getAuthorities().stream()
                .anyMatch(it -> "admin:transcode:all:list".equals(it.getAuthority()));
        attributes.put("adminId", loginAdminVO.getId());
        attributes.put("canViewAll", canViewAll);
        attributes.put("scope", (scope == null || scope.isBlank()) ? "mine" : scope);
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception
    ) {
        // no-op
    }
}

