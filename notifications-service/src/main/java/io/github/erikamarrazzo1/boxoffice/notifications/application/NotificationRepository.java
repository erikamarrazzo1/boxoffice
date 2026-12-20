package io.github.erikamarrazzo1.boxoffice.notifications.application;

import java.util.List;
import java.util.UUID;

import io.github.erikamarrazzo1.boxoffice.notifications.domain.Notification;

public interface NotificationRepository {

    boolean addIfAbsent(Notification notification);

    List<Notification> findByBooking(UUID bookingId);

}
