package com.medirdv.scheduling.grpc;

import com.medirdv.scheduling.core.ScheduleException;
import com.medirdv.scheduling.core.SlotLifecycleService;
import com.medirdv.scheduling.api.AvailabilityController;

import com.medirdv.contracts.scheduling.v1.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Component;

@Component
class SchedulingGrpcService extends SchedulingServiceGrpc.SchedulingServiceImplBase {
    private final SlotLifecycleService lifecycle;
    private final AvailabilityController availability;
    SchedulingGrpcService(SlotLifecycleService lifecycle, AvailabilityController availability) { this.lifecycle = lifecycle; this.availability = availability; }

    @Override public void getAvailableSlots(GetAvailableSlotsRequest request, StreamObserver<GetAvailableSlotsResponse> observer) {
        respond(observer, () -> {
            var slots = availability.available(request.getDoctorId(), request.getFrom(), request.getTo());
            var response = GetAvailableSlotsResponse.newBuilder();
            for (var slot : slots) response.addSlots(Slot.newBuilder().setSlotId(slot.slotId().toString()).setDoctorId(slot.doctorId().toString())
                    .setStartAt(slot.startAt().toString()).setEndAt(slot.endAt().toString()).setStatus(SlotStatus.SLOT_STATUS_FREE).setTimezone(slot.timezone()));
            return response.build();
        });
    }
    @Override public void reserveSlot(ReserveSlotRequest request, StreamObserver<ReserveSlotResponse> observer) {
        respond(observer, () -> {
            UUID slot = uuid(request.getSlotId()), appointment = uuid(request.getAppointmentId()), patient = uuid(request.getPatientId());
            var result = lifecycle.apply("RESERVE", slot, appointment, patient, "", key(request.getIdempotencyKey()));
            var response = ReserveSlotResponse.newBuilder().setResult(code(result.code())).setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setCurrentStatus(status(result.status()));
            if (result.start() != null) response.setStartAt(result.start().toString());
            return response.build();
        });
    }
    @Override public void confirmSlot(ConfirmSlotRequest request, StreamObserver<ConfirmSlotResponse> observer) {
        respond(observer, () -> {
            var result = lifecycle.apply("CONFIRM", uuid(request.getSlotId()), uuid(request.getAppointmentId()), null, "", key(request.getIdempotencyKey()));
            return ConfirmSlotResponse.newBuilder().setResult(code(result.code())).setCurrentStatus(status(result.status())).build();
        });
    }
    @Override public void releaseSlot(ReleaseSlotRequest request, StreamObserver<ReleaseSlotResponse> observer) {
        respond(observer, () -> {
            if (request.getReason().length() > 100) throw new IllegalArgumentException();
            var result = lifecycle.apply("RELEASE", uuid(request.getSlotId()), uuid(request.getAppointmentId()), null, request.getReason(), key(request.getIdempotencyKey()));
            return ReleaseSlotResponse.newBuilder().setResult(code(result.code())).setCurrentStatus(status(result.status())).build();
        });
    }
    private UUID uuid(String value) { UUID id = UUID.fromString(value); if (!id.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException(); return id; }
    private String key(String value) { if (value.isBlank() || value.length() > 128) throw new IllegalArgumentException(); return value; }
    private OperationResult code(String value) { return OperationResult.valueOf("OPERATION_RESULT_" + value); }
    private SlotStatus status(String value) { return value == null ? SlotStatus.SLOT_STATUS_UNSPECIFIED : SlotStatus.valueOf("SLOT_STATUS_" + value); }
    private <T> void respond(StreamObserver<T> observer, Supplier<T> action) {
        try { observer.onNext(action.get()); observer.onCompleted(); }
        catch (IllegalArgumentException | ScheduleException ex) { observer.onError(Status.INVALID_ARGUMENT.withDescription("Invalid request.").asRuntimeException()); }
        catch (RuntimeException ex) { observer.onError(Status.INTERNAL.withDescription("Scheduling operation failed.").asRuntimeException()); }
    }
}
