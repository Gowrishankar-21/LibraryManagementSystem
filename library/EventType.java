package library;

/** Domain event kinds published by the service. */
public enum EventType {
    ITEM_ADDED, ITEM_BORROWED, ITEM_RETURNED, ITEM_RESERVED,
    RESERVATION_READY, RESERVATION_CANCELLED, ITEM_OVERDUE
}
