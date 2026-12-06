package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;

import com.medirdv.contracts.scheduling.v1.GetAvailableSlotsRequest;
import com.medirdv.contracts.scheduling.v1.SchedulingServiceGrpc;
import com.medirdv.contracts.scheduling.v1.SlotStatus;
import com.medirdv.contracts.scheduling.v1.ReserveSlotRequest;
import com.medirdv.contracts.scheduling.v1.ReleaseSlotRequest;
import com.medirdv.contracts.scheduling.v1.OperationResult;
import com.medirdv.contracts.scheduling.v1.ConfirmSlotRequest;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.Metadata;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class SlotContext {
    private final ManagedChannel channel;
    private final String secret;

    SlotContext(@Value("${appointment.scheduling-host:127.0.0.1}") String host,
                @Value("${appointment.scheduling-port:9093}") int port,
                @Value("${appointment.scheduling-secret:}") String secret,
                @Value("${appointment.scheduling-ca:}") String caPath) {
        if (caPath.isBlank()) {
            if (!Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) && !(host.equals("127.0.0.1") || host.equals("localhost") || host.equals("::1"))) throw new IllegalArgumentException("Plaintext Scheduling gRPC is loopback only");
            this.channel = ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
        } else {
            try { this.channel = NettyChannelBuilder.forAddress(host, port).sslContext(GrpcSslContexts.forClient().trustManager(new java.io.File(caPath)).build()).build(); }
            catch (Exception ex) { throw new IllegalArgumentException("Invalid Scheduling gRPC TLS configuration", ex); }
        }
        this.secret = secret;
    }

    public void validate(UUID doctor, UUID slot, LocalDate date) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) throw unavailable();
        var headers = new Metadata();
        headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + secret);
        var request = GetAvailableSlotsRequest.newBuilder().setDoctorId(doctor.toString())
                .setFrom(date.atStartOfDay().toInstant(ZoneOffset.UTC).minusSeconds(18 * 3600).toString())
                .setTo(date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).plusSeconds(18 * 3600).toString()).build();
        try {
            var response = SchedulingServiceGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers))
                    .withDeadlineAfter(3, TimeUnit.SECONDS).getAvailableSlots(request);
            var matching = response.getSlotsList().stream().filter(s -> s.getSlotId().equals(slot.toString())).toList();
            if (matching.size() != 1) throw invalid();
            var found = matching.get(0);
            if (!found.getDoctorId().equals(doctor.toString()) || found.getStatus() != SlotStatus.SLOT_STATUS_FREE) throw unavailable();
            try {
                if (!Instant.parse(found.getStartAt()).atZone(ZoneId.of(found.getTimezone())).toLocalDate().equals(date)) throw invalid();
            } catch (java.time.DateTimeException ex) { throw unavailable(); }
        } catch (StatusRuntimeException ex) { throw unavailable(); }
    }

    public void validateUninsured(UUID doctor, UUID slot, Instant start) {
        if (start == null || !start.isAfter(Instant.now())) throw invalid();
        var request = GetAvailableSlotsRequest.newBuilder().setDoctorId(doctor.toString()).setFrom(start.toString()).setTo(start.plusSeconds(1).toString()).build();
        try {
            var matches = stub().getAvailableSlots(request).getSlotsList().stream().filter(s -> s.getSlotId().equals(slot.toString()) && s.getDoctorId().equals(doctor.toString()) && s.getStatus() == SlotStatus.SLOT_STATUS_FREE && Instant.parse(s.getStartAt()).equals(start)).toList();
            if (matches.size() != 1) throw invalid();
        } catch (StatusRuntimeException | java.time.DateTimeException ex) { throw unavailable(); }
    }

    public Reservation reserve(UUID slot, UUID appointment, UUID patient, boolean expiryRecovery) {
        var request = ReserveSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString())
                .setPatientId(patient.toString()).setIdempotencyKey("booking-" + appointment).build();
        try {
            var result = stub().reserveSlot(request);
            if (result.getResult() == OperationResult.OPERATION_RESULT_OK || result.getResult() == OperationResult.OPERATION_RESULT_ALREADY_APPLIED) {
                if (!result.getAppointmentId().equals(appointment.toString()) || !result.getSlotId().equals(slot.toString()) || (!expiryRecovery && result.getCurrentStatus() != SlotStatus.SLOT_STATUS_PENDING)) throw unavailable();
                try { return new Reservation(true, Instant.parse(result.getStartAt())); }
                catch (java.time.DateTimeException ex) { throw unavailable(); }
            }
            if (result.getResult() == OperationResult.OPERATION_RESULT_SLOT_UNAVAILABLE || result.getResult() == OperationResult.OPERATION_RESULT_NOT_FOUND) return new Reservation(false, null);
            throw unavailable();
        } catch (StatusRuntimeException ex) { throw unavailable(); }
    }

    public void release(UUID slot, UUID appointment) {
        var request = ReleaseSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString())
                .setIdempotencyKey("booking-expiry-" + appointment).setReason("ELIGIBILITY_EXPIRED").build();
        try {
            var result = stub().releaseSlot(request);
            if (result.getResult() != OperationResult.OPERATION_RESULT_OK && result.getResult() != OperationResult.OPERATION_RESULT_ALREADY_APPLIED) throw unavailable();
        } catch (StatusRuntimeException ex) { throw unavailable(); }
    }

    public void decide(UUID slot, UUID appointment, String action) {
        try {
            OperationResult result;
            if (action.equals("CONFIRM")) {
                var request = ConfirmSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setIdempotencyKey("doctor-confirm-" + appointment).build();
                result = stub().confirmSlot(request).getResult();
            } else {
                var request = ReleaseSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setIdempotencyKey("doctor-decline-" + appointment).setReason("DOCTOR_DECLINED").build();
                result = stub().releaseSlot(request).getResult();
            }
            if (result != OperationResult.OPERATION_RESULT_OK && result != OperationResult.OPERATION_RESULT_ALREADY_APPLIED) throw unavailable();
        } catch (StatusRuntimeException ex) { throw unavailable(); }
    }

    public void cancel(UUID slot, UUID appointment) {
        var request = ReleaseSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString())
                .setIdempotencyKey("appointment-cancel-" + appointment).setReason("APPOINTMENT_CANCELLED").build();
        try {
            var result = stub().releaseSlot(request).getResult();
            if (result != OperationResult.OPERATION_RESULT_OK && result != OperationResult.OPERATION_RESULT_ALREADY_APPLIED) throw unavailable();
        } catch (StatusRuntimeException ex) { throw unavailable(); }
    }

    private SchedulingServiceGrpc.SchedulingServiceBlockingStub stub() {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32) throw unavailable();
        var headers = new Metadata(); headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer " + secret);
        return SchedulingServiceGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers)).withDeadlineAfter(3, TimeUnit.SECONDS);
    }
    public record Reservation(boolean reserved, Instant startAt) {}

    @PreDestroy void close() { channel.shutdownNow(); }
    private static AppointmentException invalid() { return new AppointmentException(HttpStatus.BAD_REQUEST, "INVALID_SLOT_CONTEXT", "Slot or service date is invalid or unavailable."); }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "SCHEDULING_UNAVAILABLE", "Scheduling is temporarily unavailable."); }
}
