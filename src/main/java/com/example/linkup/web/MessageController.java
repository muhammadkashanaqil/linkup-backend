package com.example.linkup.web;

import com.example.linkup.model.ChatConnection;
import com.example.linkup.repo.ConnectionRepository;
import com.example.linkup.repo.MessageRepository;
import com.example.linkup.util.MessageMapper;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/messages")
public class MessageController {
    private final MessageRepository messages;
    private final ConnectionRepository conns;
    private final MessageMapper mapper;

    public MessageController(MessageRepository messages, ConnectionRepository conns, MessageMapper mapper) {
        this.messages = messages;
        this.conns = conns;
        this.mapper = mapper;
    }

    /** Messages that were sent to me since a server timestamp (used after being offline). Max 500 per call. */
    @GetMapping("/sync")
    public List<Dtos.MessageDto> sync(@AuthenticationPrincipal UUID me,
                                      @RequestParam(defaultValue = "0") long since) {
        List<UUID> ids = conns.findForUser(me, ChatConnection.Status.ACCEPTED).stream().map(c -> c.id).toList();
        if (ids.isEmpty()) return List.of();
        return messages.sync(ids, me, since, PageRequest.of(0, 500)).stream().map(mapper::toDto).toList();
    }
}
