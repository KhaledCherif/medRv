package com.medirdv.auth.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class VerificationMailer {
    private final JavaMailSender sender;
    private final String from;
    private final String frontendUrl;

    VerificationMailer(JavaMailSender sender, @Value("${spring.mail.username}") String from,
                       @Value("${auth.frontend-url}") String frontendUrl) {
        this.sender = sender;
        this.from = from;
        this.frontendUrl = frontendUrl;
    }

    public void sendVerification(String recipient, String token) {
        sendLink(recipient, token, "/auth/verify-email", "mediRdv - Verify your email", "Verify your mediRdv email address using this link:");
    }

    public void sendMagicLink(String recipient, String token) {
        sendLink(recipient, token, "/auth/magic-link", "mediRdv - Sign in", "Sign in to mediRdv using this link:");
    }

    private void sendLink(String recipient, String token, String path, String subject, String text) {
        if (from.isBlank()) throw new IllegalStateException("Gmail sender is not configured");
        String link = UriComponentsBuilder.fromHttpUrl(frontendUrl).path(path)
                .queryParam("token", token).build().encode().toUriString();
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(text + "\n\n" + link);
        sender.send(message);
    }
}
