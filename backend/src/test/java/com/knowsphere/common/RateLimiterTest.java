package com.knowsphere.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    @Test
    void blocksAfterLimitAndRecoversWhenWindowPasses() {
        AtomicLong now = new AtomicLong(1_000);
        RateLimiter limiter = new RateLimiter(now::get);
        Duration minute = Duration.ofMinutes(1);
        for (int i = 0; i < 3; i++) limiter.check("k", 3, minute);
        ApiException e = assertThrows(ApiException.class, () -> limiter.check("k", 3, minute));
        assertEquals(429, e.status().value());
        now.addAndGet(61_000);
        limiter.check("k", 3, minute);
    }

    @Test
    void keysAreIndependent() {
        RateLimiter limiter = new RateLimiter(() -> 5_000L);
        limiter.check("a", 1, Duration.ofMinutes(1));
        limiter.check("b", 1, Duration.ofMinutes(1));
        assertThrows(ApiException.class, () -> limiter.check("a", 1, Duration.ofMinutes(1)));
    }
}
