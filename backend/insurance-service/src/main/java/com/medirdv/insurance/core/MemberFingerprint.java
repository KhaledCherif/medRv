package com.medirdv.insurance.core;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class MemberFingerprint {
    private final String secret;
    MemberFingerprint(@Value("${insurance.appointment-secret:}") String secret) { this.secret = secret; }
    String of(String member) {
        try {
            if (secret.length() < 32) throw new IllegalStateException();
            Mac mac = Mac.getInstance("HmacSHA256"); mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] key = mac.doFinal("medirdv/insurance/eligibility-member/v1".getBytes(StandardCharsets.UTF_8));
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(member.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new IllegalStateException("Unable to verify eligibility member", ex); }
    }
}
