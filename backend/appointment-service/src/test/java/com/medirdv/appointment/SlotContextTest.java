package com.medirdv.appointment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.medirdv.contracts.scheduling.v1.*;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.stub.StreamObserver;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class SlotContextTest {
    @Test void validatesLocalDateAcrossMidnightAndRejectsOlderScheduling() throws Exception {
        var doctor = UUID.randomUUID(); var slot = UUID.randomUUID();
        var timezone = new java.util.concurrent.atomic.AtomicReference<>("Europe/Paris");
        Server server = ServerBuilder.forPort(0).addService(new SchedulingServiceGrpc.SchedulingServiceImplBase() {
            @Override public void getAvailableSlots(GetAvailableSlotsRequest request, StreamObserver<GetAvailableSlotsResponse> observer) {
                observer.onNext(GetAvailableSlotsResponse.newBuilder().addSlots(Slot.newBuilder().setDoctorId(doctor.toString()).setSlotId(slot.toString()).setStartAt("2026-12-10T23:30:00Z").setStatus(SlotStatus.SLOT_STATUS_FREE).setTimezone(timezone.get())).build());
                observer.onCompleted();
            }
        }).build().start();
        var context = new SlotContext("127.0.0.1", server.getPort(), "test-only-scheduling-secret-123456789");
        try {
            context.validate(doctor, slot, LocalDate.parse("2026-12-11"));
            assertThatThrownBy(() -> context.validate(doctor, slot, LocalDate.parse("2026-12-10"))).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
            timezone.set("");
            assertThatThrownBy(() -> context.validate(doctor, slot, LocalDate.parse("2026-12-11"))).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        } finally { context.close(); server.shutdownNow(); }
    }
}
