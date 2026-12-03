package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;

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
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.nio.file.Files;
import java.security.KeyStore;
import javax.net.ssl.KeyManagerFactory;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;

class SlotContextTest {
    @Test void tlsVerifiesSchedulingServerIdentity(@TempDir Path temp) throws Exception {
        Path storePath = temp.resolve("server.p12"), certPath = temp.resolve("server.pem");
        String keytool = Path.of(System.getProperty("java.home"), "bin", System.getProperty("os.name").startsWith("Windows") ? "keytool.exe" : "keytool").toString();
        var generate = new ProcessBuilder(keytool, "-genkeypair", "-alias", "server", "-keyalg", "RSA", "-storetype", "PKCS12", "-keystore", storePath.toString(), "-storepass", "testpass", "-keypass", "testpass", "-dname", "CN=localhost", "-ext", "SAN=dns:localhost", "-validity", "1", "-noprompt").redirectErrorStream(true).start();
        assertThat(generate.getInputStream().readAllBytes()).isNotNull();
        assertThat(generate.waitFor()).isZero();
        var export = new ProcessBuilder(keytool, "-exportcert", "-rfc", "-alias", "server", "-keystore", storePath.toString(), "-storepass", "testpass", "-file", certPath.toString()).redirectErrorStream(true).start();
        export.getInputStream().readAllBytes(); assertThat(export.waitFor()).isZero();
        var store = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(storePath)) { store.load(input, "testpass".toCharArray()); }
        var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()); keys.init(store, "testpass".toCharArray());
        var doctor = UUID.randomUUID(); var slot = UUID.randomUUID();
        var server = NettyServerBuilder.forPort(0).sslContext(GrpcSslContexts.configure(io.grpc.netty.shaded.io.netty.handler.ssl.SslContextBuilder.forServer(keys)).build()).addService(new SchedulingServiceGrpc.SchedulingServiceImplBase() {
            @Override public void getAvailableSlots(GetAvailableSlotsRequest request, StreamObserver<GetAvailableSlotsResponse> observer) {
                observer.onNext(GetAvailableSlotsResponse.newBuilder().addSlots(Slot.newBuilder().setDoctorId(doctor.toString()).setSlotId(slot.toString()).setStartAt("2026-12-10T10:00:00Z").setStatus(SlotStatus.SLOT_STATUS_FREE).setTimezone("UTC")).build()); observer.onCompleted();
            }
        }).build().start();
        var trusted = new SlotContext("localhost", server.getPort(), "test-only-scheduling-secret-123456789", certPath.toString());
        var wrongHost = new SlotContext("127.0.0.1", server.getPort(), "test-only-scheduling-secret-123456789", certPath.toString());
        try {
            trusted.validate(doctor, slot, LocalDate.parse("2026-12-10"));
            assertThatThrownBy(() -> wrongHost.validate(doctor, slot, LocalDate.parse("2026-12-10"))).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
            assertThatThrownBy(() -> new SlotContext("scheduling", server.getPort(), "test-only-scheduling-secret-123456789", "")).isInstanceOf(IllegalArgumentException.class);
        } finally { trusted.close(); wrongHost.close(); server.shutdownNow(); }
    }
    @Test void reservationAndReleaseUseStableKeys() throws Exception {
        var slot = UUID.randomUUID(); var appointment = UUID.randomUUID(); var patient = UUID.randomUUID();
        Server server = ServerBuilder.forPort(0).addService(new SchedulingServiceGrpc.SchedulingServiceImplBase() {
            @Override public void reserveSlot(ReserveSlotRequest request, StreamObserver<ReserveSlotResponse> observer) {
                assertThat(request.getIdempotencyKey()).isEqualTo("booking-" + appointment);
                observer.onNext(ReserveSlotResponse.newBuilder().setSlotId(slot.toString()).setAppointmentId(appointment.toString()).setResult(OperationResult.OPERATION_RESULT_ALREADY_APPLIED).setCurrentStatus(SlotStatus.SLOT_STATUS_PENDING).setStartAt("2026-12-11T10:00:00Z").build()); observer.onCompleted();
            }
            @Override public void releaseSlot(ReleaseSlotRequest request, StreamObserver<ReleaseSlotResponse> observer) {
                assertThat(request.getIdempotencyKey()).isEqualTo("booking-expiry-" + appointment);
                observer.onNext(ReleaseSlotResponse.newBuilder().setResult(OperationResult.OPERATION_RESULT_ALREADY_APPLIED).setCurrentStatus(SlotStatus.SLOT_STATUS_BOOKED).build()); observer.onCompleted();
            }
        }).build().start();
        var context = new SlotContext("127.0.0.1", server.getPort(), "test-only-scheduling-secret-123456789", "");
        try {
            assertThat(context.reserve(slot, appointment, patient, false).reserved()).isTrue();
            context.release(slot, appointment);
        } finally { context.close(); server.shutdownNow(); }
    }
    @Test void validatesLocalDateAcrossMidnightAndRejectsOlderScheduling() throws Exception {
        var doctor = UUID.randomUUID(); var slot = UUID.randomUUID();
        var timezone = new java.util.concurrent.atomic.AtomicReference<>("Europe/Paris");
        Server server = ServerBuilder.forPort(0).addService(new SchedulingServiceGrpc.SchedulingServiceImplBase() {
            @Override public void getAvailableSlots(GetAvailableSlotsRequest request, StreamObserver<GetAvailableSlotsResponse> observer) {
                observer.onNext(GetAvailableSlotsResponse.newBuilder().addSlots(Slot.newBuilder().setDoctorId(doctor.toString()).setSlotId(slot.toString()).setStartAt("2026-12-10T23:30:00Z").setStatus(SlotStatus.SLOT_STATUS_FREE).setTimezone(timezone.get())).build());
                observer.onCompleted();
            }
        }).build().start();
        var context = new SlotContext("127.0.0.1", server.getPort(), "test-only-scheduling-secret-123456789", "");
        try {
            context.validate(doctor, slot, LocalDate.parse("2026-12-11"));
            assertThatThrownBy(() -> context.validate(doctor, slot, LocalDate.parse("2026-12-10"))).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
            timezone.set("");
            assertThatThrownBy(() -> context.validate(doctor, slot, LocalDate.parse("2026-12-11"))).isInstanceOfSatisfying(AppointmentException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        } finally { context.close(); server.shutdownNow(); }
    }
}
