package com.example.linkup.ws;

import com.example.linkup.model.Attachment;
import com.example.linkup.model.ChatConnection;
import com.example.linkup.model.MessageEntity;
import com.example.linkup.repo.AttachmentRepository;
import com.example.linkup.repo.ConnectionRepository;
import com.example.linkup.repo.MessageRepository;
import com.example.linkup.util.MessageMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * Envelope format (both directions): {"type": "...", "payload": {...}}
 * Client -> server: MESSAGE, ACK_DELIVERED
 * Server -> client: MESSAGE, ACK (status SENT or DELIVERED), EVENT, ERROR
 */
@Component
public class ChatWebSocketHandler extends TextWebSocketHandler {
    private static final Set<String> TYPES = Set.of("TEXT", "IMAGE", "VIDEO", "FILE", "AUDIO");
    private static final long SEVEN_DAYS = 7L * 24 * 3600 * 1000;

    private final SessionRegistry sessions;
    private final ObjectMapper om;
    private final MessageRepository messages;
    private final ConnectionRepository conns;
    private final AttachmentRepository attachments;
    private final MessageMapper mapper;

    public ChatWebSocketHandler(SessionRegistry sessions, ObjectMapper om, MessageRepository messages,
                                ConnectionRepository conns, AttachmentRepository attachments, MessageMapper mapper) {
        this.sessions = sessions;
        this.om = om;
        this.messages = messages;
        this.conns = conns;
        this.attachments = attachments;
        this.mapper = mapper;
    }

    private static UUID uid(WebSocketSession s) {
        return (UUID) s.getAttributes().get("userId");
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession s) {
        UUID me = uid(s);
        sessions.add(me, s);
        // Tell the sender about deliveries that happened while they were offline.
        long since = System.currentTimeMillis() - SEVEN_DAYS;
        for (MessageEntity m : messages.findBySenderIdAndDeliveredAtGreaterThan(me, since)) {
            sessions.send(me, "ACK", Map.of("id", m.id.toString(), "status", "DELIVERED"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession s, CloseStatus status) {
        sessions.remove(uid(s), s);
    }

    @Override
    protected void handleTextMessage(WebSocketSession s, TextMessage tm) {
        UUID me = uid(s);
        try {
            JsonNode root = om.readTree(tm.getPayload());
            String type = root.path("type").asText();
            JsonNode p = root.path("payload");
            switch (type) {
                case "MESSAGE" -> onMessage(me, p);
                case "ACK_DELIVERED" -> onDelivered(me, p);
                case "REACTION" -> onReaction(me, p);
                case "TYPING" -> onTyping(me, p);
                default -> { /* ignore unknown types */ }
            }
        } catch (Exception e) {
            sessions.send(me, "ERROR", Map.of("code", "BAD_REQUEST", "text", String.valueOf(e.getMessage())));
        }
    }

    private void onMessage(UUID me, JsonNode p) {
        UUID id = UUID.fromString(p.path("id").asText());
        UUID connId = UUID.fromString(p.path("connectionId").asText());
        String type = p.path("type").asText("TEXT");
        String body = p.hasNonNull("body") ? p.get("body").asText() : null;
        UUID attId = (p.hasNonNull("attachmentId") && !p.get("attachmentId").asText().isBlank())
                ? UUID.fromString(p.get("attachmentId").asText()) : null;
        long sentAt = p.path("sentAt").asLong(System.currentTimeMillis());
        UUID replyTo = (p.hasNonNull("replyToId") && !p.get("replyToId").asText().isBlank())
                ? UUID.fromString(p.get("replyToId").asText()) : null;

        ChatConnection c = conns.findById(connId).orElse(null);
        boolean member = c != null && (c.requesterId.equals(me) || c.receiverId.equals(me));
        if (!member || c.status != ChatConnection.Status.ACCEPTED) {
            error(me, id, "NOT_CONNECTED", "You are not connected to this user");
            return;
        }
        boolean valid = TYPES.contains(type) && (body == null || body.length() <= 4000)
                && ("TEXT".equals(type) ? (body != null && !body.isBlank()) : attId != null);
        if (!valid) {
            error(me, id, "BAD_MESSAGE", "Invalid message");
            return;
        }
        if (attId != null) {
            Attachment a = attachments.findById(attId).orElse(null);
            if (a == null || !connId.equals(a.connectionId)) {
                error(me, id, "BAD_ATTACHMENT", "Unknown attachment");
                return;
            }
        }

        MessageEntity m = messages.findById(id).orElse(null);
        boolean fresh = false;
        if (m == null) {
            m = new MessageEntity();
            m.id = id;
            m.connectionId = connId;
            m.senderId = me;
            m.type = type;
            m.body = body;
            m.attachmentId = attId;
            m.replyToId = replyTo;
            m.sentAt = sentAt;
            m.serverTime = System.currentTimeMillis();
            messages.save(m);
            fresh = true;
        } else if (!m.senderId.equals(me)) {
            error(me, id, "DUPLICATE_ID", "Message id already used");
            return;
        }

        sessions.send(me, "ACK", Map.of("id", id.toString(), "status", "SENT"));
        if (fresh) {
            UUID other = c.requesterId.equals(me) ? c.receiverId : c.requesterId;
            sessions.send(other, "MESSAGE", mapper.toDto(m));
        }
    }

    private void onDelivered(UUID me, JsonNode p) {
        UUID id = UUID.fromString(p.path("id").asText());
        messages.findById(id).ifPresent(m -> {
            if (m.senderId.equals(me)) return;
            ChatConnection c = conns.findById(m.connectionId).orElse(null);
            if (c == null || !(c.requesterId.equals(me) || c.receiverId.equals(me))) return;
            if (m.deliveredAt == null) {
                m.deliveredAt = System.currentTimeMillis();
                messages.save(m);
            }
            sessions.send(m.senderId, "ACK", Map.of("id", id.toString(), "status", "DELIVERED"));
        });
    }

    private static boolean activeMember(ChatConnection c, UUID me) {
        return c != null && c.status == ChatConnection.Status.ACCEPTED
                && (c.requesterId.equals(me) || c.receiverId.equals(me));
    }

    private static UUID other(ChatConnection c, UUID me) {
        return c.requesterId.equals(me) ? c.receiverId : c.requesterId;
    }

    /** Typing indicator: relayed live, never stored. */
    private void onTyping(UUID me, JsonNode p) {
        UUID connId = UUID.fromString(p.path("connectionId").asText());
        ChatConnection c = conns.findById(connId).orElse(null);
        if (activeMember(c, me)) {
            sessions.send(other(c, me), "TYPING", Map.of("connectionId", connId.toString()));
        }
    }

    /** Reactions are relayed live (an empty emoji removes the reaction), never stored. */
    private void onReaction(UUID me, JsonNode p) {
        UUID id = UUID.fromString(p.path("id").asText());
        String emoji = p.path("emoji").asText("");
        if (emoji.length() > 8) return;
        messages.findById(id).ifPresent(m -> {
            ChatConnection c = conns.findById(m.connectionId).orElse(null);
            if (activeMember(c, me)) {
                sessions.send(other(c, me), "REACTION",
                        Map.of("id", id.toString(), "emoji", emoji, "userId", me.toString()));
            }
        });
    }

    private void error(UUID to, UUID id, String code, String text) {
        Map<String, String> payload = new HashMap<>();
        payload.put("id", id.toString());
        payload.put("code", code);
        payload.put("text", text);
        sessions.send(to, "ERROR", payload);
    }
}
