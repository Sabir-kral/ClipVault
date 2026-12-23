package com.ClipVault.demo.Controller;

import com.ClipVault.demo.Entity.User;
import com.ClipVault.demo.Repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public static final String SESSION_USER_ID = "CLIPVAULT_USER_ID";

    private final UserRepository userRepo;
    private final PasswordEncoder encoder;
    private final SecurityContextRepository contextRepo;

    public AuthController(UserRepository userRepo, PasswordEncoder encoder, SecurityContextRepository contextRepo) {
        this.userRepo = userRepo;
        this.encoder = encoder;
        this.contextRepo = contextRepo;
    }

    public record AuthRequest(String username, String password) {}

    private void authenticate(User user, HttpServletRequest req, HttpServletResponse res) {
        var auth = new UsernamePasswordAuthenticationToken(
                user.getUsername(),
                null,
                List.of(new SimpleGrantedAuthority(user.getRole()))
        );
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
        contextRepo.saveContext(context, req, res);
        req.getSession(true).setAttribute(SESSION_USER_ID, user.getId());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@RequestBody AuthRequest req,
                                        HttpServletRequest request,
                                        HttpServletResponse response) {
        String username = req.username() == null ? "" : req.username().trim().toLowerCase();
        String password = req.password() == null ? "" : req.password();
        if (!username.matches("^[a-z0-9_.-]{3,32}$") || password.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid username or password");
        }
        if (userRepo.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }

        User user = new User();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setRole("ROLE_USER");
        user.setBanned(false);
        userRepo.save(user);

        authenticate(user, request, response);
        return Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole());
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody AuthRequest req,
                                     HttpServletRequest request,
                                     HttpServletResponse response) {
        String username = req.username() == null ? "" : req.username().trim().toLowerCase();
        String password = req.password() == null ? "" : req.password();
        User user = userRepo.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials"));

        if (!encoder.matches(password, user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        if (user.isBanned()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account banned");
        }

        authenticate(user, request, response);
        return Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpSession session) {
        SecurityContextHolder.clearContext();
        session.invalidate();
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Object idObj = session.getAttribute(SESSION_USER_ID);
        if (!(idObj instanceof Long userId)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in");
        }
        User user = userRepo.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        if (user.isBanned()) {
            session.invalidate();
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account banned");
        }
        return Map.of("id", user.getId(), "username", user.getUsername(), "role", user.getRole());
    }
}
