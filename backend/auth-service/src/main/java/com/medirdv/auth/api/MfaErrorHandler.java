package com.medirdv.auth.api;

import com.medirdv.auth.error.MfaUnauthorizedException;
import com.medirdv.auth.error.TooManyMfaAttemptsException;
import com.medirdv.auth.error.InvalidDisableCodeException;
import com.medirdv.auth.error.InvalidMfaCodeException;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(assignableTypes = {MfaController.class, MfaChallengeController.class})
class MfaErrorHandler {
    record ApiError(String code, String message) { }
    @ExceptionHandler(MfaUnauthorizedException.class)
    ResponseEntity<ApiError> unauthorized() { return error(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication or verification failed."); }
    @ExceptionHandler(InvalidDisableCodeException.class)
    ResponseEntity<ApiError> wrongDisableCode() { return error(HttpStatus.UNAUTHORIZED, "INVALID_MFA_CODE", "The verification code was not accepted."); }
    @ExceptionHandler(InvalidMfaCodeException.class)
    ResponseEntity<ApiError> wrongCode() { return error(HttpStatus.BAD_REQUEST, "INVALID_MFA_CODE", "The verification code or request was not accepted."); }
    @ExceptionHandler(TooManyMfaAttemptsException.class)
    ResponseEntity<ApiError> limited() { return error(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "Too many attempts. Try again later."); }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ApiError> invalid() { return error(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "The request is invalid."); }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> failure() { return error(HttpStatus.INTERNAL_SERVER_ERROR, "MFA_FAILED", "The request could not be completed."); }
    private ResponseEntity<ApiError> error(HttpStatus status, String code, String message) { return ResponseEntity.status(status).body(new ApiError(code, message)); }
}
