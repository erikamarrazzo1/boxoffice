package io.github.erikamarrazzo1.boxoffice.booking.adapter.in.scheduling;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import io.github.erikamarrazzo1.boxoffice.booking.application.BookingService;

@Component
class BookingExpiryJob {

    private final BookingService bookings;

    BookingExpiryJob(BookingService bookings) {
        this.bookings = bookings;
    }

    @Scheduled(fixedDelayString = "${booking.expiry.poll-interval:1s}")
    void expireOverdueBookings() {
        bookings.findOverdue().forEach(bookings::expire);
    }

}
