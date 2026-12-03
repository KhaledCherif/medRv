package com.medirdv.auth.security;

import static org.assertj.core.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MfaSecretCipherTest {
    @Test void encryptsWithRandomNonceAndBindsSecretToAccount() {
        var cipher = new MfaSecretCipher("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=");
        UUID account = UUID.randomUUID();
        String first = cipher.encrypt(account, "SYNTHETICSECRET");
        String second = cipher.encrypt(account, "SYNTHETICSECRET");
        assertThat(first).isNotEqualTo(second).doesNotContain("SYNTHETICSECRET");
        assertThat(cipher.decrypt(account, first)).isEqualTo("SYNTHETICSECRET");
        assertThatThrownBy(() -> cipher.decrypt(UUID.randomUUID(), first)).isInstanceOf(IllegalStateException.class);
    }
    @Test void rejectsMissingEncryptionKey() {
        assertThatThrownBy(() -> new MfaSecretCipher("").encrypt(UUID.randomUUID(), "SYNTHETICSECRET")).isInstanceOf(IllegalStateException.class);
    }
}
