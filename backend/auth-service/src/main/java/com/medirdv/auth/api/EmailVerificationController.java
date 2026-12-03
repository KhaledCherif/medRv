package com.medirdv.auth.api;

import com.medirdv.auth.workflow.EmailVerificationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class EmailVerificationController {
    private final EmailVerificationService service;
    EmailVerificationController(EmailVerificationService service) { this.service = service; }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.OK)
    void verify(@Valid @RequestBody VerificationRequest request) { service.verify(request.token()); }

    record VerificationRequest(@NotEmpty String token) {
        @Override public String toString() { return "VerificationRequest[token=REDACTED]"; }
    }
}
