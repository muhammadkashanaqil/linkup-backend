package com.example.linkup.web;

import com.example.linkup.model.Attachment;
import com.example.linkup.model.User;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class Dtos {
    private Dtos() {}

    public record RegisterReq(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_]{3,20}$", message = "3-20 letters, numbers or underscore") String username,
            @NotBlank @Size(min = 6, max = 72, message = "must be 6-72 characters") String password,
            @Size(max = 40) String displayName) {}

    public record LoginReq(@NotBlank String username, @NotBlank String password) {}

    public record RefreshReq(@NotBlank String refreshToken) {}

    public record UserDto(String id, String username, String displayName, String about, long avatarVersion) {}

    public record UpdateProfileReq(@NotBlank @Size(max = 40) String displayName, @Size(max = 140) String about) {}

    public record AvailableRes(boolean available) {}

    public record AuthRes(String accessToken, String refreshToken, UserDto user) {}

    public record RequestCreate(@NotBlank String username) {}

    public record ActionReq(@NotBlank String action) {}

    public record ConnectionDto(String id, UserDto other, String status, String pairSecret, boolean incoming) {}

    public record RequestsRes(List<ConnectionDto> incoming, List<ConnectionDto> outgoing) {}

    public record AttachmentDto(String id, String fileName, String mimeType, long sizeBytes, String sha256) {}

    public record MessageDto(String id, String connectionId, String senderId, String type, String body,
                             AttachmentDto attachment, String replyToId, long sentAt, long serverTime) {}

    public static UserDto toDto(User u) {
        return new UserDto(u.id.toString(), u.username, u.displayName, u.about, u.avatarVersion);
    }

    public static AttachmentDto toDto(Attachment a) {
        return new AttachmentDto(a.id.toString(), a.fileName, a.mimeType, a.sizeBytes, a.sha256);
    }
}
