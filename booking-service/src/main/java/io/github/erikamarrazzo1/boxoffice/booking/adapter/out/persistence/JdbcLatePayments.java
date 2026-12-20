package io.github.erikamarrazzo1.boxoffice.booking.adapter.out.persistence;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.booking.application.LatePayments;
import io.github.erikamarrazzo1.boxoffice.booking.domain.Booking;

@Repository
class JdbcLatePayments implements LatePayments {

    private final JdbcClient jdbc;

    JdbcLatePayments(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean recordIfAbsent(UUID paymentId, Booking booking, Instant recordedAt) {
        return jdbc.sql("""
                insert into late_payments (payment_id, booking_id, booking_status, recorded_at)
                values (:paymentId, :bookingId, :status, :recordedAt)
                on conflict do nothing
                """)
                .param("paymentId", paymentId)
                .param("bookingId", booking.id())
                .param("status", booking.status().name())
                .param("recordedAt", recordedAt.atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

}
