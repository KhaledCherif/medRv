package com.medirdv.profile.core;

import org.springframework.http.HttpStatus;

public class ProfileException extends RuntimeException {
    final HttpStatus status;
    final String code;
    public ProfileException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
    public HttpStatus status() { return status; }
    public String code() { return code; }
}
