package com.knowsphere.api;

import com.knowsphere.api.ApiDtos.*;
import com.knowsphere.support.SupportService;
import com.knowsphere.security.AuthContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/support")
public class SupportController {
    private final SupportService support;
    private final AuthContext context;

    public SupportController(SupportService support, AuthContext context) {
        this.support = support;
        this.context = context;
    }

    @PostMapping("/contact")
    public ResponseEntity<Map<String, String>> contact(@Valid @RequestBody ContactRequest r, HttpServletRequest http) {
        support.submit(context.optionalUserId().orElse(null), r.name(), r.email(), r.subject(), r.message(), http.getRemoteAddr());
        return ResponseEntity.accepted().body(Map.of("message", "Thanks! Your message has been received."));
    }

    /** Admin only (enforced in SecurityConfig). */
    @GetMapping("/messages")
    public List<SupportMessageDto> messages() {
        return support.recent().stream()
                .map(m -> new SupportMessageDto(m.id(), m.name(), m.email(), m.subject(), m.body(), m.status(), m.createdAt())).toList();
    }
}
