package com.upimesh.service.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single-channel WebSocket broadcaster.
 *
 * Every dashboard client subscribes to /ws/events and receives every event
 * the backend pushes — mesh state changes, fraud alerts, settlement events,
 * retry-engine progress, etc. The client filters in JS.
 *
 * For multi-instance deployments we'd replace this with Redis pub/sub.
 */
@Component
public class MeshEventBroadcaster extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(MeshEventBroadcaster.class);
    private final Set<WebSocketSession> sessions = ConcurrentHashMap.newKeySet();
    private final ObjectMapper json = new ObjectMapper();

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.add(session);
        log.info("[WS] client connected. total={}", sessions.size());
        broadcastTo(session, "HELLO", Map.of("clients", sessions.size()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session);
        log.info("[WS] client disconnected. total={}", sessions.size());
    }

    public void broadcast(String type, Object payload) {
        String message;
        try {
            message = json.writeValueAsString(Map.of(
                    "type", type,
                    "timestamp", Instant.now().toString(),
                    "data", payload
            ));
        } catch (Exception e) {
            log.warn("[WS] failed to serialize broadcast: {}", e.getMessage());
            return;
        }
        TextMessage msg = new TextMessage(message);
        for (WebSocketSession s : sessions) {
            try {
                if (s.isOpen()) s.sendMessage(msg);
            } catch (Exception e) {
                log.debug("[WS] send failed: {}", e.getMessage());
            }
        }
    }

    private void broadcastTo(WebSocketSession s, String type, Object payload) {
        try {
            s.sendMessage(new TextMessage(json.writeValueAsString(Map.of(
                    "type", type, "timestamp", Instant.now().toString(), "data", payload))));
        } catch (Exception ignored) {}
    }

    public int activeClients() { return sessions.size(); }
}
