package com.knowsphere.security;

import com.knowsphere.common.ApiException;
import com.knowsphere.common.RateLimiter;
import com.knowsphere.config.AppProperties;
import com.knowsphere.persistence.SpaceRepository;
import com.knowsphere.persistence.UserRepository;
import com.knowsphere.persistence.UserRepository.UserRow;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    public record AuthResult(String token, long expiresInSeconds, UserRow user) {}

    private final UserRepository users;
    private final SpaceRepository spaces;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final RateLimiter limiter;
    private final AppProperties props;
    private final String dummyHash;

    public AuthService(UserRepository users, SpaceRepository spaces, PasswordEncoder encoder, JwtService jwt,
                       RateLimiter limiter, AppProperties props) {
        this.users = users;
        this.spaces = spaces;
        this.encoder = encoder;
        this.jwt = jwt;
        this.limiter = limiter;
        this.props = props;
        this.dummyHash = encoder.encode("not-a-real-password");   // used to equalise login timing for unknown e-mails
    }

    public static String normalizeEmail(String email) { return email.strip().toLowerCase(Locale.ROOT); }

    static void checkPasswordStrength(String pw) {
        boolean letter = pw.chars().anyMatch(Character::isLetter);
        boolean digit = pw.chars().anyMatch(Character::isDigit);
        if (!letter || !digit) {
            throw ApiException.badRequest("weak_password", "Password must be at least 10 characters and contain letters and numbers.");
        }
    }

    @Transactional
    public AuthResult register(String email, String displayName, String password, String clientIp) {
        limiter.check("register:" + clientIp, props.rateLimit().loginPerMinute(), Duration.ofMinutes(1));
        checkPasswordStrength(password);
        UserRow user;
        try {
            user = users.insert(normalizeEmail(email), displayName.strip(), encoder.encode(password), "USER");
        } catch (DuplicateKeyException e) {
            // Deliberately vague: do not confirm which e-mail addresses already have accounts.
            throw ApiException.conflict("registration_failed", "We couldn't create an account with those details.");
        }
        spaces.create("My knowledge", user.id());
        return new AuthResult(jwt.issue(user.id(), user.role()), jwt.ttlSeconds(), user);
    }

    public AuthResult login(String email, String password, String clientIp) {
        String normalized = normalizeEmail(email);
        int limit = props.rateLimit().loginPerMinute();
        limiter.check("login-ip:" + clientIp, limit * 3, Duration.ofMinutes(1));
        limiter.check("login-email:" + normalized, limit, Duration.ofMinutes(1));
        UserRow user = users.findByEmail(normalized).orElse(null);
        boolean ok = encoder.matches(password, user != null ? user.passwordHash() : dummyHash);
        if (user == null || !ok) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_credentials", "Invalid e-mail or password.");
        }
        return new AuthResult(jwt.issue(user.id(), user.role()), jwt.ttlSeconds(), user);
    }

    public UserRow me(UUID userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication required."));
    }
}
