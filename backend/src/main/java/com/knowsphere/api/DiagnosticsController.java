package com.knowsphere.api;

import com.knowsphere.common.RateLimiter;
import com.knowsphere.evaluation.ProviderDiagnostics;
import com.knowsphere.security.AuthContext;
import java.time.Duration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin only (enforced in SecurityConfig). Never returns keys: only model names, the endpoint host and pass/fail details. */
@RestController
@RequestMapping("/api/v1/admin")
public class DiagnosticsController {
    private final ProviderDiagnostics diagnostics;
    private final RateLimiter limiter;
    private final AuthContext context;

    public DiagnosticsController(ProviderDiagnostics diagnostics, RateLimiter limiter, AuthContext context) {
        this.diagnostics = diagnostics;
        this.limiter = limiter;
        this.context = context;
    }

    @GetMapping("/diagnostics")
    public ProviderDiagnostics.Result diagnostics() {
        limiter.check("diagnostics:" + context.userId(), 10, Duration.ofMinutes(1));
        return diagnostics.run();
    }
}
