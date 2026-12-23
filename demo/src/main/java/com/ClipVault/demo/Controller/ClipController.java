package com.ClipVault.demo.Controller;

import com.ClipVault.demo.Entity.Clip;
import com.ClipVault.demo.Entity.User;
import com.ClipVault.demo.Repository.ClipRepository;
import com.ClipVault.demo.Repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/clips")
public class ClipController {

    private final ClipRepository repo;
    private final UserRepository userRepo;

    public ClipController(ClipRepository repo, UserRepository userRepo) {
        this.repo = repo;
        this.userRepo = userRepo;
    }

    public record ClipPatchRequest(String title, String url, String tag) {}

    private User requireActiveUser(HttpSession session) {
        Object idObj = session.getAttribute(AuthController.SESSION_USER_ID);
        if (!(idObj instanceof Long userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login required");
        }
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.isBanned()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account banned");
        }
        return user;
    }

    public static String validateHttpUrl(String raw) {
        if (raw == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL is required");
        }
        String trimmed = raw.trim();
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) || uri.getHost() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "URL must use http or https");
            }
            return trimmed;
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid URL");
        }
    }

    @GetMapping
    public List<Clip> all(@RequestParam(required = false) String q, HttpSession session) {
        User user = requireActiveUser(session);
        List<Clip> clips = repo.findAllByUserIdOrderByCreatedAtDesc(user.getId());
        if (q == null || q.isBlank()) return clips;
        String needle = q.trim().toLowerCase();
        return clips.stream()
                .filter(c ->
                        (c.getTitle() != null && c.getTitle().toLowerCase().contains(needle)) ||
                                (c.getUrl() != null && c.getUrl().toLowerCase().contains(needle)) ||
                                (c.getTag() != null && c.getTag().toLowerCase().contains(needle))
                )
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Clip create(@RequestBody Clip clip, HttpSession session) {
        User user = requireActiveUser(session);
        if (clip.getTitle() == null || clip.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        clip.setUser(user);
        clip.setTitle(clip.getTitle().trim());
        clip.setUrl(validateHttpUrl(clip.getUrl()));
        if (clip.getTag() != null) {
            String t = clip.getTag().trim();
            clip.setTag(t.isEmpty() ? null : t);
        }
        return repo.save(clip);
    }

    @PutMapping("/{id}")
    public Clip update(@PathVariable Long id, @RequestBody ClipPatchRequest req, HttpSession session) {
        User user = requireActiveUser(session);
        Clip clip = repo.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clip not found"));

        if (req.title() != null && !req.title().isBlank()) clip.setTitle(req.title().trim());
        if (req.url() != null && !req.url().isBlank()) clip.setUrl(validateHttpUrl(req.url()));
        if (req.tag() != null) {
            String t = req.tag().trim();
            clip.setTag(t.isEmpty() ? null : t);
        }
        return repo.save(clip);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, HttpSession session) {
        User user = requireActiveUser(session);
        Clip clip = repo.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Clip not found"));
        repo.delete(clip);
    }
}
