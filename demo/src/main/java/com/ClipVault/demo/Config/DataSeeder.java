package com.ClipVault.demo.Config;

import com.ClipVault.demo.Entity.User;
import com.ClipVault.demo.Repository.UserRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository userRepo;
    private final PasswordEncoder encoder;

    public DataSeeder(UserRepository userRepo, PasswordEncoder encoder) {
        this.userRepo = userRepo;
        this.encoder = encoder;
    }

    @Override
    public void run(String... args) {
        if (!userRepo.existsByUsername("admin")) {
            String rawPassword = System.getenv().getOrDefault("CLIPVAULT_ADMIN_PASSWORD", "ChangeMe123!");
            User admin = new User();
            admin.setUsername("admin");
            admin.setPasswordHash(encoder.encode(rawPassword));
            admin.setRole("ROLE_ADMIN");
            admin.setBanned(false);
            userRepo.save(admin);
        }
    }
}
