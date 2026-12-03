package com.medirdv.auth.api;

import com.medirdv.auth.error.MfaUnauthorizedException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = SessionController.class)
class SessionErrorHandler {
    record ApiError(String code, String message) { }
    @ExceptionHandler(MfaUnauthorizedException.class)
    ResponseEntity<ApiError> unauthorized() { return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new ApiError("UNAUTHORIZED", "Authentication is required.")); }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() { return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError("SESSION_FAILED", "The request could not be completed.")); }
}
