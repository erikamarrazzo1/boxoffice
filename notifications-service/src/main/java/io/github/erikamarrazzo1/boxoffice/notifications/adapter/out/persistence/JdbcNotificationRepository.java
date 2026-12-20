package io.github.erikamarrazzo1.boxoffice.notifications.adapter.out.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import io.github.erikamarrazzo1.boxoffice.notifications.application.NotificationRepository;
import io.github.erikamarrazzo1.boxoffice.notifications.domain.Notification;

@Repository
class JdbcNotificationRepository implements NotificationRepository {

    private final JdbcClient jdbc;

    JdbcNotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean addIfAbsent(Notification notification) {
        return jdbc.sql("""
                insert into notifications (event_id, booking_id, recipient, subject, body, sent_at)
                values (:eventId, :bookingId, :recipient, :subject, :body, :sentAt)
                on conflict do nothing
                """)
                .param("eventId", notification.eventId())
                .param("bookingId", notification.bookingId())
                .param("recipient", notification.recipient())
                .param("subject", notification.subject())
                .param("body", notification.body())
                .param("sentAt", notification.sentAt().atOffset(ZoneOffset.UTC))
                .update() == 1;
    }

    @Override
    public List<Notification> findByBooking(UUID bookingId) {
        return jdbc.sql("""
                select event_id, booking_id, recipient, subject, body, sent_at from notifications
                where booking_id = :bookingId order by sent_at
                """)
                .param("bookingId", bookingId)
                .query((row, index) -> new Notification(row.getObject("event_id", UUID.class),
                        row.getObject("booking_id", UUID.class), row.getString("recipient"),
                        row.getString("subject"), row.getString("body"),
                        row.getObject("sent_at", OffsetDateTime.class).toInstant()))
                .list();
    }

}
