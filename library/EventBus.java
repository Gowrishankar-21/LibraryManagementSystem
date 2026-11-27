package library;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** EVENT HANDLING: observer pattern. Listeners subscribe per event type or to everything. */
public class EventBus {
    private final Map<EventType, List<LibraryEventListener>> byType = new EnumMap<>(EventType.class);
    private final List<LibraryEventListener> all = new ArrayList<>();

    public void subscribe(EventType type, LibraryEventListener l) {
        byType.computeIfAbsent(type, t -> new ArrayList<>()).add(l);
    }

    public void subscribeAll(LibraryEventListener l) { all.add(l); }

    public void publish(LibraryEvent e) {
        byType.getOrDefault(e.type(), List.of()).forEach(l -> l.onEvent(e));
        all.forEach(l -> l.onEvent(e));
    }
}
