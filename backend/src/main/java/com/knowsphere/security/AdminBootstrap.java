package com.knowsphere.security;

import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.SpaceRepository;
import com.knowsphere.persistence.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the first administrator from ADMIN_EMAIL / ADMIN_PASSWORD (environment only).
 * Administrators are never created through public registration, so nobody can claim the role by signing up.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private final AppProperties props;
    private final UserRepository users;
    private final SpaceRepository spaces;
    private final PasswordEncoder encoder;

    public AdminBootstrap(AppProperties props, UserRepository users, SpaceRepository spaces, PasswordEncoder encoder) {
        this.props = props;
        this.users = users;
        this.spaces = spaces;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String email = props.security().adminEmail();
        String password = props.security().adminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) return;
        String normalized = AuthService.normalizeEmail(email);
        if (users.findByEmail(normalized).isPresent()) return;
        if (password.length() < 10 || password.toLowerCase().contains("replace_me")) {
            log.warn("ADMIN_PASSWORD is too short or still a placeholder; admin account was not created.");
            return;
        }
        var admin = users.insert(normalized, "Administrator", encoder.encode(password), "ADMIN");
        spaces.create("Admin knowledge", admin.id());
        log.info("Administrator account created.");
    }
}
