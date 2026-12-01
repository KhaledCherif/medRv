package com.medirdv.auth;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenLoggingTest {
    @Test void requestAndResponseStringsDoNotExposeTokens() {
        assertThat(new MagicLinkController.Consume("secret-link").toString()).doesNotContain("secret-link");
        assertThat(new EmailVerificationController.VerificationRequest("secret-verification").toString()).doesNotContain("secret-verification");
        assertThat(new MagicLinkController.TokenResponse("secret-jwt", "Bearer", 900, UUID.randomUUID(), List.of("PATIENT")).toString()).doesNotContain("secret-jwt");
    }
}
