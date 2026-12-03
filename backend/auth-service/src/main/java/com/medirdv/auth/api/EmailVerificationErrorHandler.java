package com.medirdv.auth.api;

import com.medirdv.auth.error.InvalidVerificationTokenException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = EmailVerificationController.class)
class EmailVerificationErrorHandler {
    record ApiError(String code, String message) { }

    @ExceptionHandler({InvalidVerificationTokenException.class, MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalid() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_VERIFICATION_TOKEN", "The verification link is invalid or has expired."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError("VERIFICATION_FAILED", "Verification could not be completed. Please try again."));
    }
}
