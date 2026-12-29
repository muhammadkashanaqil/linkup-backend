package com.example.linkup.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "attachments")
public class Attachment {
    /** Also the object name inside the Supabase Storage bucket. */
    @Id public UUID id;
    @Column(name = "file_name", nullable = false) public String fileName;
    @Column(name = "mime_type", nullable = false) public String mimeType;
    @Column(name = "size_bytes") public long sizeBytes;
    @Column(length = 64) public String sha256;
    @Column(name = "uploader_id") public UUID uploaderId;
    @Column(name = "connection_id") public UUID connectionId;
    @Column(name = "created_at") public Instant createdAt = Instant.now();
}
