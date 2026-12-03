package com.medirdv.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TokenLoggingTest {
    @Test void requestAndResponseStringsDoNotExposeTokens() {
        assertThat(new MagicLinkController.Consume("secret-link").toString()).doesNotContain("secret-link");
        assertThat(new EmailVerificationController.VerificationRequest("secret-verification").toString()).doesNotContain("secret-verification");
        assertThat(new MagicLinkController.TokenResponse("secret-jwt", "Bearer", 900, UUID.randomUUID(), List.of("PATIENT")).toString()).doesNotContain("secret-jwt");
        assertThat(new MfaController.Setup("secret-key", "otpauth://secret-key").toString()).doesNotContain("secret-key");
        assertThat(new MfaController.Challenge(true, "secret-challenge", 300).toString()).doesNotContain("secret-challenge");
        assertThat(new MfaChallengeController.Request("secret-challenge", "123456").toString()).doesNotContain("secret-challenge", "123456");
        assertThat(new MfaController.Code("123456").toString()).doesNotContain("123456");
        assertThat(new SessionController.CurrentUser(UUID.randomUUID(), "person@example.test", List.of("PATIENT"), true).toString()).doesNotContain("person@example.test");
    }
}
