package com.example.linkup.ws;

import com.example.linkup.security.JwtService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/** Validates the JWT sent in the Authorization header when the WebSocket connection is opened. */
@Component
public class JwtHandshakeInterceptor implements HandshakeInterceptor {
    private final JwtService jwt;

    public JwtHandshakeInterceptor(JwtService jwt) {
        this.jwt = jwt;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler handler,
                                   Map<String, Object> attributes) {
        String auth = req.getHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            try {
                attributes.put("userId", jwt.userIdOf(auth.substring(7), "access"));
                return true;
            } catch (Exception ignored) {
                // fall through to 401
            }
        }
        res.setStatusCode(HttpStatus.UNAUTHORIZED);
        return false;
    }

    @Override
    public void afterHandshake(ServerHttpRequest req, ServerHttpResponse res, WebSocketHandler handler, Exception ex) {
    }
}
