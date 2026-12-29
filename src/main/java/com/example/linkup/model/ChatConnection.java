package com.example.linkup.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** One row per pair of users. A conversation is simply an ACCEPTED connection. */
@Entity
@Table(name = "connections",
        uniqueConstraints = @UniqueConstraint(columnNames = {"requester_id", "receiver_id"}))
public class ChatConnection {
    public enum Status { PENDING, ACCEPTED, REJECTED, BLOCKED }

    @Id public UUID id = UUID.randomUUID();
    @Column(name = "requester_id", nullable = false) public UUID requesterId;
    @Column(name = "receiver_id", nullable = false) public UUID receiverId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 12) public Status status = Status.PENDING;
    /** Random secret created on accept. Used by the phones to authenticate each other over Bluetooth. */
    @Column(name = "pair_secret") public String pairSecret;
    @Column(name = "blocked_by") public UUID blockedBy;
    @Column(name = "created_at") public Instant createdAt = Instant.now();
    @Column(name = "responded_at") public Instant respondedAt;
}
