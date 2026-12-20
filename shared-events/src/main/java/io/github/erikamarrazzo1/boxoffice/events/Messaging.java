package io.github.erikamarrazzo1.boxoffice.events;

/**
 * Names shared by producers and consumers. Messages are keyed by booking id, so all the events
 * of a booking land on the same partition and keep their order.
 */
public final class Messaging {

    public static final String BOOKING_EVENTS_TOPIC = "booking-events";
    public static final String PAYMENT_EVENTS_TOPIC = "payment-events";

    /** Header carrying the simple name of the event record, for example {@code BookingCreated}. */
    public static final String EVENT_TYPE_HEADER = "event-type";

    private Messaging() {
    }

}
