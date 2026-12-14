package com.knowsphere.security;

import com.knowsphere.common.ApiException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/** Resolves the authenticated user from the validated JWT. Controllers never accept a user id from the client. */
@Component
public class AuthContext {
    public UUID userId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken t) {
            try {
                return UUID.fromString(t.getToken().getSubject());
            } catch (IllegalArgumentException | NullPointerException e) {
                throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication required.");
            }
        }
        throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication required.");
    }

    /** The caller's id if a valid token was supplied, otherwise empty (for endpoints that allow anonymous use). */
    public java.util.Optional<UUID> optionalUserId() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof JwtAuthenticationToken) return java.util.Optional.of(userId());
        return java.util.Optional.empty();
    }
}
