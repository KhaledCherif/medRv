package com.medirdv.appointment;

import org.springframework.http.HttpStatus;

class AppointmentException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    AppointmentException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    HttpStatus status() { return status; }
    String code() { return code; }
}
