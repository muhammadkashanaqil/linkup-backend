package com.example.linkup.web;

import com.example.linkup.model.ChatConnection;
import com.example.linkup.model.ChatConnection.Status;
import com.example.linkup.model.User;
import com.example.linkup.repo.ConnectionRepository;
import com.example.linkup.repo.UserRepository;
import com.example.linkup.ws.SessionRegistry;
import jakarta.validation.Valid;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/connections")
public class ConnectionController {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ConnectionRepository conns;
    private final UserRepository users;
    private final SessionRegistry sessions;

    public ConnectionController(ConnectionRepository conns, UserRepository users, SessionRegistry sessions) {
        this.conns = conns;
        this.users = users;
        this.sessions = sessions;
    }

    /** Accepted contacts. The pair secret is only included for ACCEPTED connections. */
    @GetMapping
    public List<Dtos.ConnectionDto> contacts(@AuthenticationPrincipal UUID me) {
        return conns.findForUser(me, Status.ACCEPTED).stream().map(c -> dto(c, me)).toList();
    }

    @GetMapping("/blocked")
    public List<Dtos.ConnectionDto> blocked(@AuthenticationPrincipal UUID me) {
        return conns.findByStatusAndBlockedBy(Status.BLOCKED, me).stream().map(c -> dto(c, me)).toList();
    }

    @GetMapping("/requests")
    public Dtos.RequestsRes requests(@AuthenticationPrincipal UUID me) {
        return new Dtos.RequestsRes(
                conns.findByReceiverIdAndStatus(me, Status.PENDING).stream().map(c -> dto(c, me)).toList(),
                conns.findByRequesterIdAndStatus(me, Status.PENDING).stream().map(c -> dto(c, me)).toList());
    }

    @PostMapping("/requests")
    public Dtos.ConnectionDto send(@AuthenticationPrincipal UUID me, @Valid @RequestBody Dtos.RequestCreate body) {
        User target = users.findByUsername(body.username().trim().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if (target.id.equals(me)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You cannot add yourself");
        }
        ChatConnection c = conns.findBetween(me, target.id).orElse(null);
        if (c != null) {
            switch (c.status) {
                case PENDING -> throw new ResponseStatusException(HttpStatus.CONFLICT, "A request is already pending");
                case ACCEPTED -> throw new ResponseStatusException(HttpStatus.CONFLICT, "You are already connected");
                case BLOCKED -> throw new ResponseStatusException(HttpStatus.CONFLICT, "Request not possible");
                case REJECTED -> { /* allowed: ask again */ }
            }
            c.requesterId = me;
            c.receiverId = target.id;
            c.status = Status.PENDING;
            c.pairSecret = null;
            c.respondedAt = null;
        } else {
            c = new ChatConnection();
            c.requesterId = me;
            c.receiverId = target.id;
        }
        conns.save(c);
        sessions.sendEvent(target.id, "REQUEST_RECEIVED", dto(c, target.id));
        return dto(c, me);
    }

    @PutMapping("/{id}")
    public Dtos.ConnectionDto respond(@AuthenticationPrincipal UUID me, @PathVariable UUID id,
                                      @Valid @RequestBody Dtos.ActionReq req) {
        ChatConnection c = conns.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found"));
        boolean isReceiver = c.receiverId.equals(me);
        boolean isRequester = c.requesterId.equals(me);
        if (!isReceiver && !isRequester) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not found");

        String action = req.action().toUpperCase(Locale.ROOT);
        switch (action) {
            case "ACCEPT" -> {
                if (!isReceiver || c.status != Status.PENDING) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nothing to accept");
                }
                c.status = Status.ACCEPTED;
                c.pairSecret = newSecret();
            }
            case "REJECT" -> {
                if (!isReceiver || c.status != Status.PENDING) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nothing to reject");
                }
                c.status = Status.REJECTED;
            }
            case "BLOCK" -> {
                c.status = Status.BLOCKED;
                c.blockedBy = me;
            }
            case "UNBLOCK" -> {
                if (c.status != Status.BLOCKED || !me.equals(c.blockedBy)) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nothing to unblock");
                }
                c.status = c.pairSecret == null ? Status.REJECTED : Status.ACCEPTED;
                c.blockedBy = null;
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown action");
        }
        c.respondedAt = Instant.now();
        conns.save(c);

        UUID other = isReceiver ? c.requesterId : c.receiverId;
        if (action.equals("ACCEPT")) {
            sessions.sendEvent(other, "REQUEST_ACCEPTED", dto(c, other));
        } else if (action.equals("BLOCK") || action.equals("UNBLOCK")) {
            sessions.sendEvent(other, "CONTACTS_CHANGED", dto(c, other));
        }
        return dto(c, me);
    }

    private Dtos.ConnectionDto dto(ChatConnection c, UUID me) {
        UUID otherId = c.requesterId.equals(me) ? c.receiverId : c.requesterId;
        User other = users.findById(otherId).orElseThrow();
        return new Dtos.ConnectionDto(c.id.toString(), Dtos.toDto(other), c.status.name(),
                c.status == Status.ACCEPTED ? c.pairSecret : null, c.receiverId.equals(me));
    }

    private static String newSecret() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
