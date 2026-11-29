package com.weizi.common.config.webSocket;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final TranscodeWsHandler transcodeWsHandler;
    private final TranscodeWsAuthInterceptor transcodeWsAuthInterceptor;
    private final AdminNotificationWsHandler adminNotificationWsHandler;
    private final AdminNotificationWsAuthInterceptor adminNotificationWsAuthInterceptor;

    public WebSocketConfig(
            TranscodeWsHandler transcodeWsHandler,
            TranscodeWsAuthInterceptor transcodeWsAuthInterceptor,
            AdminNotificationWsHandler adminNotificationWsHandler,
            AdminNotificationWsAuthInterceptor adminNotificationWsAuthInterceptor
    ) {
        this.transcodeWsHandler = transcodeWsHandler;
        this.transcodeWsAuthInterceptor = transcodeWsAuthInterceptor;
        this.adminNotificationWsHandler = adminNotificationWsHandler;
        this.adminNotificationWsAuthInterceptor = adminNotificationWsAuthInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(transcodeWsHandler, "/admin/transcode/ws")
                .addInterceptors(transcodeWsAuthInterceptor)
                .setAllowedOrigins("*");
        registry.addHandler(adminNotificationWsHandler, "/admin/notification/ws")
                .addInterceptors(adminNotificationWsAuthInterceptor)
                .setAllowedOrigins("*");
    }
}
