package com.example.linkup.web;

import com.example.linkup.model.Attachment;
import com.example.linkup.model.ChatConnection;
import com.example.linkup.repo.AttachmentRepository;
import com.example.linkup.repo.ConnectionRepository;
import com.example.linkup.util.Hex;
import com.example.linkup.util.StorageService;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/files")
public class FileController {
    private static final Set<String> SAFE_INLINE = Set.of("image/jpeg", "image/png", "image/gif", "image/webp",
            "video/mp4", "video/3gpp", "video/webm");

    private final AttachmentRepository attachments;
    private final ConnectionRepository conns;
    private final StorageService storage;
    private final long maxBytes;

    public FileController(AttachmentRepository attachments, ConnectionRepository conns, StorageService storage,
                          @Value("${app.max-file-bytes}") long maxBytes) {
        this.attachments = attachments;
        this.conns = conns;
        this.storage = storage;
        this.maxBytes = maxBytes;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Dtos.AttachmentDto upload(@AuthenticationPrincipal UUID me,
                                     @RequestParam("file") MultipartFile file,
                                     @RequestParam("connectionId") UUID connectionId,
                                     @RequestParam(value = "sha256", required = false) String clientSha)
            throws IOException {
        requireMember(me, connectionId);
        if (file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");
        if (file.getSize() > maxBytes) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "File too large (max " + (maxBytes >> 20) + " MB)");
        }
        byte[] data = file.getBytes();
        String sha = sha256(data);
        if (clientSha != null && !clientSha.isBlank() && !clientSha.equalsIgnoreCase(sha)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Checksum mismatch, please retry");
        }
        Attachment a = new Attachment();
        a.id = UUID.randomUUID();
        a.fileName = cleanName(file.getOriginalFilename());
        a.mimeType = cleanMime(file.getContentType());
        a.sizeBytes = data.length;
        a.sha256 = sha;
        a.uploaderId = me;
        a.connectionId = connectionId;
        storage.upload(a.id.toString(), data, a.mimeType);
        attachments.save(a);
        return Dtos.toDto(a);
    }

    @GetMapping("/{id}")
    public ResponseEntity<InputStreamResource> download(@AuthenticationPrincipal UUID me, @PathVariable UUID id)
            throws IOException {
        Attachment a = attachments.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found"));
        requireMember(me, a.connectionId);
        InputStream in = storage.download(a.id.toString());
        boolean inline = SAFE_INLINE.contains(a.mimeType);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(inline ? a.mimeType : "application/octet-stream"))
                .contentLength(a.sizeBytes)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        (inline ? "inline" : "attachment") + "; filename=\"" + a.fileName + "\"")
                .body(new InputStreamResource(in));
    }

    private void requireMember(UUID me, UUID connectionId) {
        ChatConnection c = conns.findById(connectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed"));
        boolean member = c.requesterId.equals(me) || c.receiverId.equals(me);
        if (!member || c.status != ChatConnection.Status.ACCEPTED) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not allowed");
        }
    }

    private static String sha256(byte[] data) {
        try {
            return Hex.of(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Never trust the client: strip path characters and odd symbols. */
    private static String cleanName(String n) {
        if (n == null || n.isBlank()) return "file";
        String s = n.replaceAll("[^A-Za-z0-9._ -]", "_");
        return s.length() > 100 ? s.substring(s.length() - 100) : s;
    }

    private static String cleanMime(String m) {
        return (m != null && m.matches("^[a-z]+/[a-z0-9.+-]+$")) ? m : "application/octet-stream";
    }
}
