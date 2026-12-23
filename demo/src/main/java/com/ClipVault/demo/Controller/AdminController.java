package com.ClipVault.demo.Controller;

import com.ClipVault.demo.Entity.AuditLog;
import com.ClipVault.demo.Entity.Clip;
import com.ClipVault.demo.Entity.User;
import com.ClipVault.demo.Repository.AuditLogRepository;
import com.ClipVault.demo.Repository.ClipRepository;
import com.ClipVault.demo.Repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final UserRepository userRepo;
    private final ClipRepository clipRepo;
    private final AuditLogRepository auditRepo;
    private final PasswordEncoder encoder;

    public AdminController(UserRepository userRepo,
                           ClipRepository clipRepo,
                           AuditLogRepository auditRepo,
                           PasswordEncoder encoder) {
        this.userRepo = userRepo;
        this.clipRepo = clipRepo;
        this.auditRepo = auditRepo;
        this.encoder = encoder;
    }

    public record UserView(Long id, String username, String role, boolean banned, int clipCount, LocalDateTime createdAt) {}
    public record UserUpdateRequest(String username, String password, String role, Boolean banned) {}
    public record ClipView(Long id, Long userId, String ownerUsername, String title, String url, String tag, LocalDateTime createdAt) {}
    public record ClipUpdateRequest(String title, String url, String tag) {}

    private String actorName(Principal p) {
        return p != null ? p.getName() : "admin";
    }

    @GetMapping("/users")
    public List<UserView> listUsers() {
        return userRepo.findAll().stream()
                .map(u -> new UserView(
                        u.getId(),
                        u.getUsername(),
                        u.getRole(),
                        u.isBanned(),
                        clipRepo.findAllByUserIdOrderByCreatedAtDesc(u.getId()).size(),
                        u.getCreatedAt()
                ))
                .toList();
    }

    @PutMapping("/users/{id}")
    public Map<String, Object> updateUser(@PathVariable Long id,
                                          @RequestBody UserUpdateRequest req,
                                          Principal principal) {
        User user = userRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        boolean isSelf = principal != null && principal.getName().equals(user.getUsername());
        if (isSelf) {
            if (Boolean.TRUE.equals(req.banned())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot ban your own account");
            }
            if (req.role() != null && !"ROLE_ADMIN".equals(req.role())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot demote your own admin account");
            }
        }

        if (req.username() != null && !req.username().isBlank()) {
            String nextName = req.username().trim().toLowerCase();
            if (!nextName.matches("^[a-z0-9_.-]{3,32}$")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid username");
            }
            if (!nextName.equals(user.getUsername()) && userRepo.existsByUsername(nextName)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
            }
            user.setUsername(nextName);
        }
        if (req.password() != null && !req.password().isBlank()) {
            if (req.password().length() < 6) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be at least 6 characters");
            }
            user.setPasswordHash(encoder.encode(req.password()));
        }
        if (req.role() != null && ("ROLE_USER".equals(req.role()) || "ROLE_ADMIN".equals(req.role()))) {
            user.setRole(req.role());
        }
        if (req.banned() != null) {
            user.setBanned(req.banned());
        }
        userRepo.save(user);
        auditRepo.save(new AuditLog(actorName(principal), "UPDATE_USER", "userId=" + id + " banned=" + user.isBanned() + " role=" + user.getRole()));
        return Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole(), "banned", user.isBanned());
    }

    @DeleteMapping("/users/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@PathVariable Long id, Principal principal) {
        User user = userRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        if ("admin".equals(user.getUsername()) || (principal != null && principal.getName().equals(user.getUsername()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot delete admin account");
        }
        clipRepo.deleteAllByUserId(user.getId());
        userRepo.delete(user);
        auditRepo.save(new AuditLog(actorName(principal), "DELETE_USER", "userId=" + id + " username=" + user.getUsername()));
    }

    @GetMapping("/clips")
    public List<ClipView> listClips(@RequestParam(required = false) Long userId) {
        List<Clip> clips = userId != null
                ? clipRepo.findAllByUserIdOrderByCreatedAtDesc(userId)
                : clipRepo.findAllByOrderByCreatedAtDesc();
        return clips.stream()
                .map(c -> new ClipView(
                        c.getId(),
                        c.getUser().getId(),
                        c.getUser().getUsername(),
                        c.getTitle(),
                        c.getUrl(),
                        c.getTag(),
                        c.getCreatedAt()
                ))
                .toList();
    }

    @PutMapping("/clips/{id}")
    public ClipView updateClip(@PathVariable Long id,
                               @RequestBody ClipUpdateRequest req,
                               Principal principal) {
        Clip clip = clipRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clip not found"));
        if (req.title() != null && !req.title().isBlank()) clip.setTitle(req.title().trim());
        if (req.url() != null && !req.url().isBlank()) clip.setUrl(ClipController.validateHttpUrl(req.url()));
        if (req.tag() != null) {
            String t = req.tag().trim();
            clip.setTag(t.isEmpty() ? null : t);
        }
        Clip saved = clipRepo.save(clip);
        auditRepo.save(new AuditLog(actorName(principal), "UPDATE_CLIP", "clipId=" + id));
        return new ClipView(saved.getId(), saved.getUser().getId(), saved.getUser().getUsername(), saved.getTitle(), saved.getUrl(), saved.getTag(), saved.getCreatedAt());
    }

    @DeleteMapping("/clips/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteClip(@PathVariable Long id, Principal principal) {
        Clip clip = clipRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clip not found"));
        clipRepo.delete(clip);
        auditRepo.save(new AuditLog(actorName(principal), "DELETE_CLIP", "clipId=" + id));
    }

    @GetMapping("/audit")
    public List<AuditLog> auditLogs() {
        return auditRepo.findTop100ByOrderByCreatedAtDesc();
    }
}
