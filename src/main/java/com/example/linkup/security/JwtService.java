package com.example.linkup.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final SecretKey key;
    private final long accessMs;
    private final long refreshMs;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.access-minutes}") long accessMinutes,
                      @Value("${app.jwt.refresh-days}") long refreshDays) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET must be at least 32 characters");
        this.key = Keys.hmacShaKeyFor(bytes);
        this.accessMs = accessMinutes * 60_000L;
        this.refreshMs = refreshDays * 86_400_000L;
    }

    public String access(UUID userId) { return build(userId, "access", accessMs); }

    public String refresh(UUID userId) { return build(userId, "refresh", refreshMs); }

    private String build(UUID id, String type, long ttl) {
        Date now = new Date();
        return Jwts.builder().subject(id.toString()).claim("typ", type)
                .issuedAt(now).expiration(new Date(now.getTime() + ttl)).signWith(key).compact();
    }

    /** Throws JwtException if the token is invalid, expired, or of the wrong type. */
    public UUID userIdOf(String token, String expectedType) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        if (!expectedType.equals(c.get("typ", String.class))) throw new JwtException("Wrong token type");
        return UUID.fromString(c.getSubject());
    }
}
