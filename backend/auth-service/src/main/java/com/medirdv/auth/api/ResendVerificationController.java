package com.medirdv.auth.api;

import com.medirdv.auth.workflow.ResendVerificationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ResendVerificationController {
    private final ResendVerificationService service;
    ResendVerificationController(ResendVerificationService service) { this.service = service; }

    @PostMapping("/api/v1/auth/verify-email/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    RegistrationController.AcceptedMessage resend(@Valid @RequestBody Request request) {
        service.resend(request.email());
        return new RegistrationController.AcceptedMessage("If verification is needed, an email will be sent.");
    }

    record Request(@NotBlank @Email @Size(max = 254) @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email) { }
}
