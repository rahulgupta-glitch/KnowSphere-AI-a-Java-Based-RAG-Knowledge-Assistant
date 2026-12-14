package com.knowsphere.security;

import com.knowsphere.common.ApiException;
import com.knowsphere.persistence.SpaceRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Single place for knowledge-space authorisation decisions. Non-members always get "not found". */
@Service
public class AccessService {
    private final SpaceRepository spaces;

    public AccessService(SpaceRepository spaces) { this.spaces = spaces; }

    /** Returns the caller's role (OWNER or MEMBER) or throws 404 if the caller has no access to the space. */
    public String requireMember(UUID spaceId, UUID userId) {
        return spaces.findRole(spaceId, userId).orElseThrow(ApiException::notFound);
    }

    public void requireOwner(UUID spaceId, UUID userId) {
        String role = requireMember(spaceId, userId);
        if (!"OWNER".equals(role)) throw ApiException.forbidden("Only the owner of this knowledge space can do that.");
    }
}
