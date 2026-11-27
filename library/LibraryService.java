package library;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Application logic. Works only with the LibraryItem abstraction, so every call to
 * getLoanPeriodDays()/calculateFine() is dispatched polymorphically to Book, Journal, etc.
 * Publishes domain events through the EventBus.
 */
public class LibraryService {
    private static final int MAX_LOANS = 5;

    private final Map<String, LibraryItem> items = new LinkedHashMap<>();
    private final List<Loan> loans = new ArrayList<>();
    private final EventBus bus;
    private LocalDate today = LocalDate.now(); // simulated library date
    private int seq = 0;

    public LibraryService(EventBus bus) { this.bus = bus; }

    public String nextId(String prefix) { return String.format("%s%03d", prefix, ++seq); }
    public LocalDate getToday() { return today; }

    public void setToday(LocalDate date) { today = date; checkOverdue(); }

    public void addItem(LibraryItem item) {
        items.put(item.getId(), item);
        publish(EventType.ITEM_ADDED, item, null, "Added \"" + item.getTitle() + "\"");
    }

    public LibraryItem getItem(String id) {
        LibraryItem item = items.get(id);
        if (item == null) throw new IllegalArgumentException("No item with id " + id);
        return item;
    }

    public List<LibraryItem> allItems() { return new ArrayList<>(items.values()); }

    /** Search by text and/or type name; either argument may be empty. */
    public List<LibraryItem> search(String text, String typeName) {
        String q = text.toLowerCase();
        return items.values().stream()
            .filter(i -> typeName.isEmpty() || i.getTypeName().equalsIgnoreCase(typeName))
            .filter(i -> q.isEmpty() || (i.getTitle() + " " + i.getDisplaySummary()).toLowerCase().contains(q))
            .collect(Collectors.toList());
    }

    public void borrow(String itemId, String memberId) {
        LibraryItem item = getItem(itemId);
        long active = loans.stream().filter(l -> l.isActive() && l.getMemberId().equals(memberId)).count();
        if (active >= MAX_LOANS) throw new IllegalStateException("Loan limit of " + MAX_LOANS + " reached");
        LocalDate due = item.borrow(memberId, today);
        loans.add(new Loan(itemId, memberId, today, due));
        publish(EventType.ITEM_BORROWED, item, memberId,
            memberId + " borrowed \"" + item.getTitle() + "\", due " + due);
    }

    /** Returns the fine charged (0 if on time). */
    public double returnItem(String itemId) {
        LibraryItem item = getItem(itemId);
        Loan loan = loans.stream()
            .filter(l -> l.isActive() && l.getItemId().equals(itemId)).findFirst()
            .orElseThrow(() -> new IllegalStateException("No active loan for " + itemId));
        double fine = item.calculateFine(item.daysOverdue(today)); // polymorphic call
        String next = item.returnItem();
        loan.close(today, fine);
        publish(EventType.ITEM_RETURNED, item, loan.getMemberId(),
            "\"" + item.getTitle() + "\" returned" + (fine > 0 ? String.format(", fine $%.2f", fine) : ""));
        if (next != null) {
            publish(EventType.RESERVATION_READY, item, next,
                "\"" + item.getTitle() + "\" is now held for " + next);
        }
        return fine;
    }

    public void reserve(String itemId, String memberId) {
        LibraryItem item = getItem(itemId);
        int pos = item.reserve(memberId);
        publish(EventType.ITEM_RESERVED, item, memberId,
            memberId + " reserved \"" + item.getTitle() + "\" (queue position " + pos + ")");
    }

    public void cancelReservation(String itemId, String memberId) {
        LibraryItem item = getItem(itemId);
        item.cancelReservation(memberId);
        publish(EventType.RESERVATION_CANCELLED, item, memberId,
            memberId + " cancelled the reservation for \"" + item.getTitle() + "\"");
    }

    public List<Loan> activeLoans() {
        return loans.stream().filter(Loan::isActive).collect(Collectors.toList());
    }

    public double currentFine(Loan loan) {
        LibraryItem item = getItem(loan.getItemId());
        return loan.isActive() ? item.calculateFine(item.daysOverdue(today)) : loan.getFine();
    }

    /** Publishes ITEM_OVERDUE once per overdue loan. */
    public void checkOverdue() {
        for (Loan l : activeLoans()) {
            LibraryItem item = getItem(l.getItemId());
            long days = item.daysOverdue(today);
            if (days > 0 && !l.isOverdueNotified()) {
                l.markNotified();
                publish(EventType.ITEM_OVERDUE, item, l.getMemberId(),
                    "\"" + item.getTitle() + "\" is " + days + " day(s) overdue (" + l.getMemberId() + ")");
            }
        }
    }

    private void publish(EventType type, LibraryItem item, String memberId, String msg) {
        bus.publish(new LibraryEvent(type, item, memberId, msg));
    }
}
