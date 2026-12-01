package com.medirdv.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
class VerificationMailer {
    private final JavaMailSender sender;
    private final String from;
    private final String frontendUrl;

    VerificationMailer(JavaMailSender sender, @Value("${spring.mail.username}") String from,
                       @Value("${auth.frontend-url}") String frontendUrl) {
        this.sender = sender;
        this.from = from;
        this.frontendUrl = frontendUrl;
    }

    void sendVerification(String recipient, String token) {
        if (from.isBlank()) throw new IllegalStateException("Gmail sender is not configured");
        String link = UriComponentsBuilder.fromHttpUrl(frontendUrl).path("/auth/verify-email")
                .queryParam("token", token).build().encode().toUriString();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject("mediRdv - Verify your email");
        message.setText("Verify your mediRdv email address using this link:\n\n" + link);
        sender.send(message);
    }
}
