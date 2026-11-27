package library;

/** Immutable event payload (Java record). */
public record LibraryEvent(EventType type, LibraryItem item, String memberId, String message) { }
