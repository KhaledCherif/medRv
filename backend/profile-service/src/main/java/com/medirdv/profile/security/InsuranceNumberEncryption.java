package com.medirdv.profile.security;

import com.medirdv.profile.core.ProfileException;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class InsuranceNumberEncryption {
    private final String key;
    private final SecureRandom random = new SecureRandom();
    public InsuranceNumberEncryption(@Value("${profile.insurance-encryption-key:}") String key) { this.key = key == null ? "" : key; }
    public String encrypt(String value) {
        try {
            byte[] bytes = Base64.getDecoder().decode(key);
            if (bytes.length != 32) throw new IllegalArgumentException();
            byte[] nonce = new byte[12]; random.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(bytes, "AES"), new GCMParameterSpec(128, nonce));
            return Base64.getEncoder().encodeToString(nonce) + ":" + Base64.getEncoder().encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "MEMBERSHIP_VERIFICATION_UNAVAILABLE", "Insurance storage is temporarily unavailable."); }
    }
    public String decrypt(String stored) {
        if (stored == null) return null;
        try {
            byte[] bytes = Base64.getDecoder().decode(key);
            String[] parts = stored.split(":", -1);
            if (bytes.length != 32 || parts.length != 2) throw new IllegalArgumentException();
            byte[] nonce = Base64.getDecoder().decode(parts[0]);
            if (nonce.length != 12) throw new IllegalArgumentException();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(bytes, "AES"), new GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(Base64.getDecoder().decode(parts[1])), StandardCharsets.UTF_8);
        } catch (Exception ex) { throw new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_DATA_UNAVAILABLE", "Profile data is temporarily unavailable."); }
    }
    public String fingerprint(String number) {
        try {
            byte[] bytes = Base64.getDecoder().decode(key);
            if (bytes.length != 32) throw new IllegalArgumentException();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(bytes, "HmacSHA256"));
            byte[] indexKey = mac.doFinal("medirdv/profile/insurance-index/v1".getBytes(StandardCharsets.UTF_8));
            mac.init(new SecretKeySpec(indexKey, "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(number.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) { throw new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "PROFILE_DATA_UNAVAILABLE", "Profile data is temporarily unavailable."); }
    }
}
