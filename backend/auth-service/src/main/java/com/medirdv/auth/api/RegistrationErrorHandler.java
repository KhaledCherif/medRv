package com.medirdv.auth.api;

import com.medirdv.auth.error.DuplicateAccountException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = RegistrationController.class)
class RegistrationErrorHandler {
    record ApiError(String code, String message) { }

    @ExceptionHandler(DuplicateAccountException.class)
    ResponseEntity<ApiError> duplicate() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new ApiError("ACCOUNT_EXISTS", "An account already exists for this email."));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalid() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "Enter a valid email and select a patient or doctor role."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError("REGISTRATION_FAILED", "Registration could not be completed. Please try again."));
    }
}
