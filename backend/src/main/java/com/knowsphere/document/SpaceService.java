package com.knowsphere.document;

import com.knowsphere.common.ApiException;
import com.knowsphere.persistence.SpaceRepository;
import com.knowsphere.persistence.SpaceRepository.MemberRow;
import com.knowsphere.persistence.SpaceRepository.SpaceRow;
import com.knowsphere.persistence.UserRepository;
import com.knowsphere.security.AccessService;
import com.knowsphere.security.AuthService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpaceService {
    private static final int MAX_SPACES_PER_USER = 20;

    private final SpaceRepository spaces;
    private final UserRepository users;
    private final AccessService access;

    public SpaceService(SpaceRepository spaces, UserRepository users, AccessService access) {
        this.spaces = spaces;
        this.users = users;
        this.access = access;
    }

    public List<SpaceRow> list(UUID userId) { return spaces.listForUser(userId); }

    @Transactional
    public UUID create(UUID userId, String name) {
        if (spaces.countOwnedBy(userId) >= MAX_SPACES_PER_USER) {
            throw ApiException.badRequest("space_limit", "You have reached the maximum number of knowledge spaces.");
        }
        return spaces.create(name.strip(), userId);
    }

    /** Owner-only. The response never reveals whether the e-mail belongs to an account. */
    public void addMember(UUID ownerId, UUID spaceId, String email) {
        access.requireOwner(spaceId, ownerId);
        users.findByEmail(AuthService.normalizeEmail(email)).ifPresent(u -> spaces.addMember(spaceId, u.id(), "MEMBER"));
    }

    public List<MemberRow> members(UUID ownerId, UUID spaceId) {
        access.requireOwner(spaceId, ownerId);
        return spaces.listMembers(spaceId);
    }

    public void removeMember(UUID ownerId, UUID spaceId, UUID userId) {
        access.requireOwner(spaceId, ownerId);
        spaces.removeMember(spaceId, userId);
    }
}
