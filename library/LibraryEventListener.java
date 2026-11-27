package library;

/** EVENT HANDLING: observer contract; implement it (or pass a lambda) to react to events. */
@FunctionalInterface
public interface LibraryEventListener {
    void onEvent(LibraryEvent event);
}
