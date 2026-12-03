package com.medirdv.auth.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class VerificationMailerTest {
    @Test void sendsMagicLinkToTheFrontendCallback() {
        JavaMailSender sender = mock(JavaMailSender.class);
        VerificationMailer mailer = new VerificationMailer(sender, "sender@example.test", "http://localhost:4200");
        mailer.sendMagicLink("patient@example.test", "synthetic-token");
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getText()).contains("http://localhost:4200/auth/magic-link?token=synthetic-token");
    }
    @Test void sendsVerificationLinkToTheRequestedAddress() {
        JavaMailSender sender = mock(JavaMailSender.class);
        VerificationMailer mailer = new VerificationMailer(sender, "sender@example.test", "http://localhost:4200");
        mailer.sendVerification("patient@example.test", "synthetic-token");
        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(message.capture());
        assertThat(message.getValue().getTo()).containsExactly("patient@example.test");
        assertThat(message.getValue().getText()).contains("http://localhost:4200/auth/verify-email?token=synthetic-token");
    }
}
