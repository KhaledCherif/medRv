package com.medirdv.scheduling.grpc;

import com.medirdv.contracts.scheduling.v1.*;
import io.grpc.*;
import io.grpc.stub.MetadataUtils;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {"scheduling.grpc.enabled=true", "scheduling.grpc.port=0", "scheduling.grpc.secret=test-only-scheduling-secret-123456789"})
class SchedulingGrpcIntegrationTest {
    @Autowired GrpcServer server;
    @Autowired JdbcTemplate jdbc;
    private ManagedChannel channel;
    private SchedulingServiceGrpc.SchedulingServiceBlockingStub stub;
    private final UUID doctor = UUID.randomUUID(), slot = UUID.randomUUID(), schedule = UUID.randomUUID();
    private final UUID appointment = UUID.randomUUID(), patient = UUID.randomUUID();

    @BeforeEach void setup() {
        jdbc.update("INSERT INTO schedules (schedule_id, doctor_id, timezone) VALUES (?, ?, 'UTC')", schedule, doctor);
        Instant start = Instant.now().plusSeconds(86400).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        jdbc.update("INSERT INTO slots (slot_id, schedule_id, doctor_id, start_at, end_at, status) VALUES (?, ?, ?, ?, ?, 'FREE')", slot, schedule, doctor, Timestamp.from(start), Timestamp.from(start.plusSeconds(1800)));
        channel = ManagedChannelBuilder.forAddress("127.0.0.1", server.boundPort()).usePlaintext().build();
        Metadata headers = new Metadata();
        headers.put(Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER), "Bearer test-only-scheduling-secret-123456789");
        stub = SchedulingServiceGrpc.newBlockingStub(channel).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(headers));
    }
    @AfterEach void stop() { channel.shutdownNow(); }

    @Test void requiresServiceAuthenticationAndValidRequests() {
        var unauthenticated = SchedulingServiceGrpc.newBlockingStub(channel);
        var error = assertThrows(StatusRuntimeException.class, () -> unauthenticated.getAvailableSlots(GetAvailableSlotsRequest.getDefaultInstance()));
        assertEquals(Status.Code.UNAUTHENTICATED, error.getStatus().getCode());
        var invalid = assertThrows(StatusRuntimeException.class, () -> stub.reserveSlot(ReserveSlotRequest.getDefaultInstance()));
        assertEquals(Status.Code.INVALID_ARGUMENT, invalid.getStatus().getCode());
    }
    @Test void availabilityIncludesScheduleTimezone() {
        jdbc.update("UPDATE schedules SET timezone = 'Europe/Paris' WHERE schedule_id = ?", schedule);
        var query = GetAvailableSlotsRequest.newBuilder().setDoctorId(doctor.toString()).setFrom(Instant.now().toString()).setTo(Instant.now().plusSeconds(172800).toString()).build();
        var returned = stub.getAvailableSlots(query).getSlotsList().stream().filter(item -> item.getSlotId().equals(slot.toString())).findFirst().orElseThrow();
        assertEquals("Europe/Paris", returned.getTimezone());
    }
    @Test void reservesConfirmsAndReleasesWithIdempotencyAndOwnership() {
        var query = GetAvailableSlotsRequest.newBuilder().setDoctorId(doctor.toString()).setFrom(Instant.now().toString()).setTo(Instant.now().plusSeconds(172800).toString()).build();
        assertTrue(stub.getAvailableSlots(query).getSlotsList().stream().anyMatch(item -> item.getSlotId().equals(slot.toString())));
        var reserve = ReserveSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setPatientId(patient.toString()).setIdempotencyKey("reserve-" + slot).build();
        var first = stub.reserveSlot(reserve);
        assertEquals(OperationResult.OPERATION_RESULT_OK, first.getResult());
        assertEquals(SlotStatus.SLOT_STATUS_PENDING, first.getCurrentStatus());
        assertTrue(stub.getAvailableSlots(query).getSlotsList().stream().noneMatch(item -> item.getSlotId().equals(slot.toString())));
        assertFalse(first.getStartAt().isEmpty());
        var retry = stub.reserveSlot(reserve);
        assertEquals(OperationResult.OPERATION_RESULT_ALREADY_APPLIED, retry.getResult());
        assertEquals(first.getStartAt(), retry.getStartAt());
        assertEquals(OperationResult.OPERATION_RESULT_IDEMPOTENCY_CONFLICT, stub.reserveSlot(reserve.toBuilder().setPatientId(UUID.randomUUID().toString()).build()).getResult());
        assertEquals(OperationResult.OPERATION_RESULT_SLOT_UNAVAILABLE, stub.reserveSlot(reserve.toBuilder().setAppointmentId(UUID.randomUUID().toString()).setIdempotencyKey("other-" + slot).build()).getResult());
        UUID secondSlot = UUID.randomUUID();
        Instant next = Instant.now().plusSeconds(90000).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        jdbc.update("INSERT INTO slots (slot_id, schedule_id, doctor_id, start_at, end_at, status) VALUES (?, ?, ?, ?, ?, 'FREE')", secondSlot, schedule, doctor, Timestamp.from(next), Timestamp.from(next.plusSeconds(1800)));
        assertEquals(OperationResult.OPERATION_RESULT_INVALID_STATE, stub.reserveSlot(reserve.toBuilder().setSlotId(secondSlot.toString()).setIdempotencyKey("second-" + slot).build()).getResult());
        var confirm = ConfirmSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setIdempotencyKey("confirm-" + slot).build();
        assertEquals(OperationResult.OPERATION_RESULT_INVALID_STATE, stub.confirmSlot(confirm.toBuilder().setAppointmentId(UUID.randomUUID().toString()).setIdempotencyKey("wrong-" + slot).build()).getResult());
        assertEquals(OperationResult.OPERATION_RESULT_OK, stub.confirmSlot(confirm).getResult());
        assertEquals(OperationResult.OPERATION_RESULT_ALREADY_APPLIED, stub.confirmSlot(confirm).getResult());
        assertEquals(SlotStatus.SLOT_STATUS_BOOKED, stub.reserveSlot(reserve).getCurrentStatus());
        var release = ReleaseSlotRequest.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setIdempotencyKey("release-" + slot).setReason("CANCELLED").build();
        assertEquals(OperationResult.OPERATION_RESULT_OK, stub.releaseSlot(release).getResult());
        assertEquals(OperationResult.OPERATION_RESULT_ALREADY_APPLIED, stub.releaseSlot(release).getResult());
        assertEquals(SlotStatus.SLOT_STATUS_FREE, stub.reserveSlot(reserve).getCurrentStatus());
        assertEquals(OperationResult.OPERATION_RESULT_IDEMPOTENCY_CONFLICT, stub.releaseSlot(release.toBuilder().setReason("OTHER").build()).getResult());
        assertEquals("FREE", jdbc.queryForObject("SELECT status FROM slots WHERE slot_id = ?", String.class, slot));
    }
}
