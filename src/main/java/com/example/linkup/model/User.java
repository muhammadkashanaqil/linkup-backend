package com.example.linkup.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "users")
public class User {
    @Id public UUID id = UUID.randomUUID();
    @Column(nullable = false, unique = true, length = 30) public String username;
    @Column(name = "display_name", nullable = false) public String displayName;
    @Column(name = "password_hash", nullable = false) public String passwordHash;
    @Column(length = 140) public String about;
    /** 0 = no profile photo, otherwise the upload time (used to refresh caches). */
    @Column(name = "avatar_version", columnDefinition = "bigint default 0 not null") public long avatarVersion;
    @Column(name = "created_at") public Instant createdAt = Instant.now();
}
