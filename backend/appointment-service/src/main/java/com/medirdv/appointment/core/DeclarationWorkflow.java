package com.medirdv.appointment.core;

import com.medirdv.appointment.integration.InsuranceEligibilityClient;
import com.medirdv.appointment.integration.DeclarationClient;

import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DeclarationWorkflow {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final InsuranceEligibilityClient eligibility;
    private final DeclarationClient declarations;
    private final AppointmentQueries queries;
    DeclarationWorkflow(JdbcTemplate jdbc, TransactionTemplate transactions, InsuranceEligibilityClient eligibility, DeclarationClient declarations, AppointmentQueries queries) {
        this.jdbc = jdbc; this.transactions = transactions; this.eligibility = eligibility; this.declarations = declarations; this.queries = queries;
    }
    public DeclarationClient.Status status(AppointmentActor.Actor actor, UUID appointmentId) {
        queries.get(actor, appointmentId);
        var ids = jdbc.query("SELECT declaration_id FROM appointment_completions WHERE appointment_id = ?", (rs, row) -> rs.getObject(1, UUID.class), appointmentId);
        if (ids.isEmpty() || ids.get(0) == null) throw new AppointmentException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Declaration not available.");
        return declarations.status(appointmentId, ids.get(0), actor);
    }
    @Scheduled(fixedDelayString = "${appointment.booking-recovery-delay-ms:30000}", initialDelayString = "${appointment.booking-recovery-delay-ms:30000}")
    void submitPending() {
        List<UUID> pending = jdbc.query("SELECT c.appointment_id FROM appointment_completions c JOIN appointments a ON a.appointment_id = c.appointment_id WHERE c.declaration_id IS NULL AND a.eligibility_check_id IS NOT NULL ORDER BY c.created_at LIMIT 50", (rs, row) -> rs.getObject(1, UUID.class));
        for (UUID id : pending) {
            try { transactions.executeWithoutResult(tx -> submit(id)); }
            catch (RuntimeException ignored) { /* retained for retry */ }
        }
    }
    private void submit(UUID id) {
        var rows = jdbc.query("SELECT a.patient_id,a.doctor_id,a.slot_id,a.eligibility_check_id,a.status,c.declaration_id FROM appointment_completions c JOIN appointments a ON a.appointment_id = c.appointment_id WHERE c.appointment_id = ? FOR UPDATE", (rs, row) -> new Pending(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getObject(3, UUID.class), rs.getObject(4, UUID.class), rs.getString(5), rs.getObject(6, UUID.class)), id);
        if (rows.isEmpty() || rows.get(0).declaration() != null) return;
        var pending = rows.get(0);
        if (!"COMPLETED".equals(pending.status())) throw new IllegalStateException("Completion state invalid");
        var check = eligibility.read(pending.patient(), pending.eligibility());
        if (!check.doctorId().equals(pending.doctor()) || !check.slotId().equals(pending.slot())) throw new IllegalStateException("Eligibility context invalid");
        UUID declaration = declarations.submit(id, pending.patient(), check);
        jdbc.update("UPDATE appointment_completions SET declaration_id = ? WHERE appointment_id = ? AND declaration_id IS NULL", declaration, id);
    }
    private record Pending(UUID patient, UUID doctor, UUID slot, UUID eligibility, String status, UUID declaration) {}
}
