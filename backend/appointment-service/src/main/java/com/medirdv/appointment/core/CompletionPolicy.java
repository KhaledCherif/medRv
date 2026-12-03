package com.medirdv.appointment.core;

import java.time.Instant;
import org.springframework.http.HttpStatus;

final class CompletionPolicy {
    private CompletionPolicy() {}

    static void requireAllowed(AppointmentActor.Actor actor, AppointmentQueries.Appointment appointment, Instant now) {
        if (!"DOCTOR".equals(actor.role()) || !appointment.doctorId().equals(actor.id()))
            throw new AppointmentException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only the assigned doctor can complete this appointment.");
        if (!"CONFIRMED".equals(appointment.status()) || now.isBefore(appointment.startAt()))
            throw new AppointmentException(HttpStatus.CONFLICT, "COMPLETION_NOT_ALLOWED", "This appointment cannot be completed yet.");
    }
}
