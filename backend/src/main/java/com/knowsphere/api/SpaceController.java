package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.document.SpaceService;
import com.knowsphere.persistence.SpaceRepository.SpaceRow;
import com.knowsphere.security.AuthContext;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces")
public class SpaceController {
    private final SpaceService spaces;
    private final AuthContext context;

    public SpaceController(SpaceService spaces, AuthContext context) {
        this.spaces = spaces;
        this.context = context;
    }

    @GetMapping
    public List<SpaceDto> list() {
        return spaces.list(context.userId()).stream().map(SpaceController::toDto).toList();
    }

    @PostMapping
    public ResponseEntity<Map<String, UUID>> create(@Valid @RequestBody CreateSpaceRequest r) {
        UUID id = spaces.create(context.userId(), r.name());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("id", id));
    }

    @GetMapping("/{id}/members")
    public List<MemberDto> members(@PathVariable UUID id) {
        return spaces.members(context.userId(), id).stream()
                .map(m -> new MemberDto(m.userId(), m.displayName(), m.email(), m.role())).toList();
    }

    @PostMapping("/{id}/members")
    public ResponseEntity<Map<String, String>> addMember(@PathVariable UUID id, @Valid @RequestBody AddMemberRequest r) {
        spaces.addMember(context.userId(), id, r.email());
        return ResponseEntity.accepted().body(Map.of("message", "If an account exists for that e-mail, it now has access."));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ResponseEntity<Void> removeMember(@PathVariable UUID id, @PathVariable UUID userId) {
        spaces.removeMember(context.userId(), id, userId);
        return ResponseEntity.noContent().build();
    }

    private static SpaceDto toDto(SpaceRow s) { return new SpaceDto(s.id(), s.name(), s.role(), s.documentCount()); }
}
