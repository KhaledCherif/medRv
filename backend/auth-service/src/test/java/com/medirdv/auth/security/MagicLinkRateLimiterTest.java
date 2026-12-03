package com.medirdv.auth.security;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class MagicLinkRateLimiterTest {
    @Test void limitsEachClientAndResetsWindow() {
        MagicLinkRateLimiter limiter = new MagicLinkRateLimiter();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        for (int i = 0; i < 10; i++) assertThat(limiter.allow("client-a", now)).isTrue();
        assertThat(limiter.allow("client-a", now)).isFalse();
        assertThat(limiter.allow("client-b", now)).isTrue();
        assertThat(limiter.allow("client-a", now.plusSeconds(60))).isTrue();
    }
}
