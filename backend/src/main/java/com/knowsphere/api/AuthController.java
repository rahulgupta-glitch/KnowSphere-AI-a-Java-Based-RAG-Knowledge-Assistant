package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.persistence.UserRepository.UserRow;
import com.knowsphere.security.AuthContext;
import com.knowsphere.security.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    private final AuthContext context;

    public AuthController(AuthService auth, AuthContext context) {
        this.auth = auth;
        this.context = context;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest r, HttpServletRequest http) {
        return toResponse(auth.register(r.email(), r.displayName(), r.password(), http.getRemoteAddr()));
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r, HttpServletRequest http) {
        return toResponse(auth.login(r.email(), r.password(), http.getRemoteAddr()));
    }

    @GetMapping("/me")
    public UserProfile me() { return profile(auth.me(context.userId())); }

    private static AuthResponse toResponse(AuthService.AuthResult r) {
        return new AuthResponse(r.token(), r.expiresInSeconds(), profile(r.user()));
    }

    private static UserProfile profile(UserRow u) { return new UserProfile(u.id(), u.email(), u.displayName(), u.role()); }
}
