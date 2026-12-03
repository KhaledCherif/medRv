package com.medirdv.scheduling.core;

import org.springframework.http.HttpStatus;

public class ScheduleException extends RuntimeException {
    final HttpStatus status;
    final String code;
    public ScheduleException(HttpStatus status, String code, String message) { super(message); this.status = status; this.code = code; }
    public HttpStatus status() { return status; }
    public String code() { return code; }
}
