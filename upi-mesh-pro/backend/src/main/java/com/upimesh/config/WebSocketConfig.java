package com.upimesh.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

import com.upimesh.service.websocket.MeshEventBroadcaster;

/**
 * Pushes live mesh / fraud / retry events to the dashboard.
 *
 * We use raw WebSockets rather than STOMP for two reasons:
 *   1. Simpler client; the dashboard only consumes a single broadcast channel.
 *   2. STOMP's framing overhead is not justified for a uniform event stream.
 */
@Configuration
@EnableWebSocket
public class WebSocketConfig implements WebSocketConfigurer {

    private final MeshEventBroadcaster broadcaster;

    public WebSocketConfig(MeshEventBroadcaster broadcaster) {
        this.broadcaster = broadcaster;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(broadcaster, "/ws/events")
                .setAllowedOriginPatterns("*");
    }
}
