package com.medirdv.auth.api;

import com.medirdv.auth.error.AccountNotFoundException;
import com.medirdv.auth.error.TooManyMagicLinkRequestsException;
import com.medirdv.auth.error.InvalidMagicLinkException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = MagicLinkController.class)
class MagicLinkErrorHandler {
    record ApiError(String code, String message) { }
    @ExceptionHandler(AccountNotFoundException.class)
    ResponseEntity<ApiError> unknown() { return error(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "No account exists for this email."); }
    @ExceptionHandler(TooManyMagicLinkRequestsException.class)
    ResponseEntity<ApiError> limited() { return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many requests. Please try again later."); }
    @ExceptionHandler({InvalidMagicLinkException.class, MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalid() { return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "The request or sign-in link is invalid or expired."); }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() { return error(HttpStatus.INTERNAL_SERVER_ERROR, "SIGN_IN_FAILED", "The request could not be completed. Please try again."); }
    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) { return ResponseEntity.status(status).body(new ApiError(code, message)); }
}
