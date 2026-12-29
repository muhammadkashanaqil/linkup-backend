package com.example.linkup.web;

import com.example.linkup.model.User;
import com.example.linkup.repo.UserRepository;
import com.example.linkup.util.RateLimiter;
import com.example.linkup.util.StorageService;
import jakarta.validation.Valid;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/users")
public class UserController {
    private static final long MAX_AVATAR = 2L * 1024 * 1024;

    private final UserRepository users;
    private final RateLimiter limiter;
    private final StorageService storage;

    public UserController(UserRepository users, RateLimiter limiter, StorageService storage) {
        this.users = users;
        this.limiter = limiter;
        this.storage = storage;
    }

    private User load(UUID id) {
        return users.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    /** Exact-match lookup only, so nobody can browse or scrape all users. */
    @GetMapping("/search")
    public Dtos.UserDto search(@AuthenticationPrincipal UUID me, @RequestParam String username) {
        limiter.check("search:" + me, 30, 60_000);
        return users.findByUsername(username.trim().toLowerCase(Locale.ROOT))
                .map(x -> Dtos.toDto(x))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No user with that username"));
    }

    @GetMapping("/me")
    public Dtos.UserDto me(@AuthenticationPrincipal UUID me) {
        return Dtos.toDto(load(me));
    }

    @PutMapping("/me")
    public Dtos.UserDto update(@AuthenticationPrincipal UUID me, @Valid @RequestBody Dtos.UpdateProfileReq r) {
        User u = load(me);
        u.displayName = r.displayName().trim();
        u.about = (r.about() == null || r.about().isBlank()) ? null : r.about().trim();
        users.save(u);
        return Dtos.toDto(u);
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Dtos.UserDto setAvatar(@AuthenticationPrincipal UUID me, @RequestParam("file") MultipartFile file)
            throws IOException {
        if (file.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Empty file");
        if (file.getSize() > MAX_AVATAR) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Photo too large");
        User u = load(me);
        storage.upload("avatars/" + me, file.getBytes(), "image/jpeg", true);
        u.avatarVersion = System.currentTimeMillis();
        users.save(u);
        return Dtos.toDto(u);
    }

    @DeleteMapping("/me/avatar")
    public Dtos.UserDto removeAvatar(@AuthenticationPrincipal UUID me) {
        User u = load(me);
        u.avatarVersion = 0;
        users.save(u);
        return Dtos.toDto(u);
    }

    /** Profile photos can be seen by any signed-in user (needed for search results and requests). */
    @GetMapping("/{id}/avatar")
    public ResponseEntity<InputStreamResource> avatar(@PathVariable UUID id) throws IOException {
        User u = load(id);
        if (u.avatarVersion == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No photo");
        InputStream in = storage.download("avatars/" + id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePrivate())
                .body(new InputStreamResource(in));
    }
}
