package com.knowsphere.evaluation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Logs a clear pass/fail line per dependency shortly after start-up, so a bad key or model name is obvious at once. */
@Component
public class ProviderSelfCheck {
    private static final Logger log = LoggerFactory.getLogger(ProviderSelfCheck.class);
    private final ProviderDiagnostics diagnostics;

    public ProviderSelfCheck(ProviderDiagnostics diagnostics) { this.diagnostics = diagnostics; }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        Thread.ofVirtual().name("provider-self-check").start(() -> {
            try {
                ProviderDiagnostics.Result r = diagnostics.run();
                for (ProviderDiagnostics.Check c : r.checks()) {
                    if (c.ok()) log.info("Self-check OK     - {}: {} ({} ms)", c.name(), c.detail(), c.latencyMs());
                    else log.warn("Self-check FAILED - {}: {} -> {}", c.name(), c.detail(), c.hint());
                }
            } catch (RuntimeException e) {
                log.warn("Self-check could not run: {}", e.getClass().getSimpleName());
            }
        });
    }
}
