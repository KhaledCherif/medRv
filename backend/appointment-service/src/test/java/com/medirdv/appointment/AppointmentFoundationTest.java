package com.medirdv.appointment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class AppointmentFoundationTest {
    @Autowired JdbcTemplate jdbc;

    @Test
    void migrationAcceptsContractStatusAndRejectsUnknownStatus() {
        insert("PENDING_CONFIRMATION");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM appointments WHERE status = 'PENDING_CONFIRMATION'", Integer.class)).isEqualTo(1);
        assertThatThrownBy(() -> insert("UNKNOWN")).isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insert(String status) {
        jdbc.update("INSERT INTO appointments (appointment_id, patient_id, doctor_id, slot_id, eligibility_check_id, start_at, status, requested_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), OffsetDateTime.now(), status, OffsetDateTime.now());
    }
}
