package com.medirdv.auth;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
class AccessTokenIssuer {
    private final String secret;
    private final Duration validity;

    AccessTokenIssuer(@Value("${auth.jwt-secret}") String secret,
                      @Value("${auth.access-token-validity}") Duration validity) {
        if (validity.isNegative() || validity.isZero() || validity.toSeconds() <= 0) throw new IllegalArgumentException("Access token validity must be positive");
        this.secret = secret;
        this.validity = validity;
    }

    void requireConfigured() {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new IllegalStateException("JWT secret must contain at least 32 bytes");
    }

    MagicLinkController.TokenResponse issue(UUID userId, String role) {
        requireConfigured();
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("medirdv-auth").subject(userId.toString())
                .issuedAt(now).expiresAt(now.plus(validity)).id(UUID.randomUUID().toString()).claim("roles", List.of(role)).build();
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256")));
        String value = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        return new MagicLinkController.TokenResponse(value, "Bearer", validity.toSeconds(), userId, List.of(role));
    }
}
