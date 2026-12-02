package com.medirdv.scheduling;

import org.springframework.http.HttpStatus;

class ScheduleException extends RuntimeException {
    final HttpStatus status;
    final String code;
    ScheduleException(HttpStatus status, String code, String message) { super(message); this.status = status; this.code = code; }
}
