package com.example.linkup.util;

import com.example.linkup.model.MessageEntity;
import com.example.linkup.repo.AttachmentRepository;
import com.example.linkup.web.Dtos;
import org.springframework.stereotype.Component;

@Component
public class MessageMapper {
    private final AttachmentRepository attachments;

    public MessageMapper(AttachmentRepository attachments) {
        this.attachments = attachments;
    }

    public Dtos.MessageDto toDto(MessageEntity m) {
        Dtos.AttachmentDto a = m.attachmentId == null ? null
                : attachments.findById(m.attachmentId).map(x -> Dtos.toDto(x)).orElse(null);
        return new Dtos.MessageDto(m.id.toString(), m.connectionId.toString(), m.senderId.toString(),
                m.type, m.body, a, m.replyToId == null ? null : m.replyToId.toString(), m.sentAt, m.serverTime);
    }
}
