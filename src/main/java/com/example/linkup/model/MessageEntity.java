package com.example.linkup.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "messages",
        indexes = @Index(name = "idx_msg_conn_time", columnList = "connection_id, server_time"))
public class MessageEntity {
    /** Created on the phone, so re-sending the same message is safe (idempotent). */
    @Id public UUID id;
    @Column(name = "connection_id", nullable = false) public UUID connectionId;
    @Column(name = "sender_id", nullable = false) public UUID senderId;
    @Column(nullable = false, length = 10) public String type;           // TEXT, IMAGE, VIDEO, FILE
    @Column(length = 4000) public String body;
    @Column(name = "attachment_id") public UUID attachmentId;
    @Column(name = "reply_to_id") public UUID replyToId;
    @Column(name = "sent_at") public long sentAt;                         // phone clock (display order)
    @Column(name = "server_time") public long serverTime;                 // server clock (used for sync)
    @Column(name = "delivered_at") public Long deliveredAt;
    @Column(length = 12) public String route = "INTERNET";
}
