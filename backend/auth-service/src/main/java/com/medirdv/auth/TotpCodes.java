package com.medirdv.auth;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.DefaultCodeVerifier;
import dev.samstevens.totp.qr.QrData;
import dev.samstevens.totp.secret.DefaultSecretGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.springframework.stereotype.Component;

@Component
class TotpCodes {
    String generateSecret() { return new DefaultSecretGenerator(32).generate(); }
    String uri(String email, String secret) {
        return new QrData.Builder().label(email).issuer("mediRdv").secret(secret).digits(6).period(30).build().getUri();
    }
    boolean valid(String secret, String code) {
        if (code == null || !code.matches("[0-9]{6}")) return false;
        var verifier = new DefaultCodeVerifier(new DefaultCodeGenerator(), new SystemTimeProvider());
        verifier.setTimePeriod(30);
        verifier.setAllowedTimePeriodDiscrepancy(1);
        return verifier.isValidCode(secret, code);
    }
}
