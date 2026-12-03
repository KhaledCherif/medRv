package com.medirdv.auth.api;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ResendVerificationController.class)
class ResendVerificationErrorHandler {
    record ApiError(String code, String message) { }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalid() {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "Enter a valid email address."));
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(new ApiError("VERIFICATION_DELIVERY_FAILED", "The request could not be completed. Please try again."));
    }
}
