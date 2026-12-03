package com.medirdv.auth.api;

import com.medirdv.auth.workflow.RegistrationService;

import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
class RegistrationController {
    private final RegistrationService service;

    RegistrationController(RegistrationService service) { this.service = service; }

    @Operation(summary = "Register a patient or doctor account")
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    AcceptedMessage register(@Valid @RequestBody RegisterRequest request) {
        service.register(request.email(), request.initialRole());
        return new AcceptedMessage("Registration accepted. Check your email for a verification link.");
    }

    record RegisterRequest(@NotBlank @Email @Size(max = 254) @Pattern(regexp = "^[^\\s@]+@[^\\s@]+$") String email,
                           @NotBlank @Pattern(regexp = "PATIENT|DOCTOR") String initialRole) { }
    record AcceptedMessage(String message) { }
}
