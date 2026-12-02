package com.medirdv.profile;

import org.springframework.http.HttpStatus;

class ProfileException extends RuntimeException {
    final HttpStatus status;
    final String code;
    ProfileException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }
}
