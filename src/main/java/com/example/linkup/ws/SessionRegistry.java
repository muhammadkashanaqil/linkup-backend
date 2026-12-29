package com.example.linkup.ws;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

/** Keeps track of which users currently have an open WebSocket and pushes JSON envelopes to them. */
@Component
public class SessionRegistry {
    private final Map<UUID, Map<String, WebSocketSession>> sessions = new ConcurrentHashMap<>();
    private final ObjectMapper om;

    public SessionRegistry(ObjectMapper om) {
        this.om = om;
    }

    public void add(UUID user, WebSocketSession s) {
        sessions.computeIfAbsent(user, k -> new ConcurrentHashMap<>())
                .put(s.getId(), new ConcurrentWebSocketSessionDecorator(s, 10_000, 512 * 1024));
    }

    public void remove(UUID user, WebSocketSession s) {
        Map<String, WebSocketSession> m = sessions.get(user);
        if (m == null) return;
        m.remove(s.getId());
        if (m.isEmpty()) sessions.remove(user, m);
    }

    /** @return true if at least one open session received the message. */
    public boolean send(UUID user, String type, Object payload) {
        Map<String, WebSocketSession> m = sessions.get(user);
        if (m == null) return false;
        String json;
        try {
            json = om.writeValueAsString(Map.of("type", type, "payload", payload));
        } catch (JsonProcessingException e) {
            return false;
        }
        boolean sent = false;
        for (WebSocketSession s : m.values()) {
            try {
                if (s.isOpen()) {
                    s.sendMessage(new TextMessage(json));
                    sent = true;
                }
            } catch (Exception ignored) {
                // a broken session is cleaned up in afterConnectionClosed
            }
        }
        return sent;
    }

    public void sendEvent(UUID user, String event, Object connection) {
        send(user, "EVENT", Map.of("event", event, "connection", connection));
    }
}
