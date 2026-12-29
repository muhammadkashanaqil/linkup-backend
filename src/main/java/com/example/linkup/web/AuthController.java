package com.example.linkup.web;

import com.example.linkup.model.User;
import com.example.linkup.repo.UserRepository;
import com.example.linkup.security.JwtService;
import com.example.linkup.util.RateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RateLimiter limiter;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt, RateLimiter limiter) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.limiter = limiter;
    }

    @GetMapping("/available")
    public Dtos.AvailableRes available(@RequestParam String username, HttpServletRequest req) {
        limiter.check("avail:" + req.getRemoteAddr(), 60, 60_000);
        String u = username.trim().toLowerCase(Locale.ROOT);
        return new Dtos.AvailableRes(u.matches("^[a-z0-9_]{3,20}$") && users.findByUsername(u).isEmpty());
    }

    @PostMapping("/register")
    public Dtos.AuthRes register(@Valid @RequestBody Dtos.RegisterReq r, HttpServletRequest req) {
        limiter.check("register:" + req.getRemoteAddr(), 20, 3_600_000);
        String uname = r.username().toLowerCase(Locale.ROOT);
        if (users.findByUsername(uname).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }
        User u = new User();
        u.username = uname;
        u.displayName = (r.displayName() == null || r.displayName().isBlank()) ? r.username() : r.displayName().trim();
        u.passwordHash = encoder.encode(r.password());
        users.save(u);
        return tokens(u);
    }

    @PostMapping("/login")
    public Dtos.AuthRes login(@Valid @RequestBody Dtos.LoginReq r, HttpServletRequest req) {
        limiter.check("login:" + req.getRemoteAddr(), 20, 60_000);
        User u = users.findByUsername(r.username().trim().toLowerCase(Locale.ROOT)).orElse(null);
        if (u == null || !encoder.matches(r.password(), u.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        }
        return tokens(u);
    }

    @PostMapping("/refresh")
    public Dtos.AuthRes refresh(@Valid @RequestBody Dtos.RefreshReq r) {
        UUID id;
        try {
            id = jwt.userIdOf(r.refreshToken(), "refresh");
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        }
        User u = users.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Unknown user"));
        return tokens(u);
    }

    private Dtos.AuthRes tokens(User u) {
        return new Dtos.AuthRes(jwt.access(u.id), jwt.refresh(u.id), Dtos.toDto(u));
    }
}
