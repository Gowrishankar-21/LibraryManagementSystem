package library;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * INHERITANCE: abstract base class holding state and behaviour shared by all resources.
 * INTERFACES: implements Borrowable, Reservable and FineCalculable.
 * ENCAPSULATION: every field is private; state changes only via borrow/returnItem/reserve/cancelReservation.
 */
public abstract class LibraryItem implements Borrowable, Reservable, FineCalculable {
    private final String id;
    private final String title;
    private final String creator;
    private final int year;
    private ItemStatus status = ItemStatus.AVAILABLE;
    private String borrowerId;
    private LocalDate dueDate;
    private String heldFor;
    private final List<String> queue = new ArrayList<>();

    protected LibraryItem(String id, String title, String creator, int year) {
        this.id = id;
        this.title = title;
        this.creator = creator;
        this.year = year;
    }

    // ---- read-only getters (controlled access) ----
    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getCreator() { return creator; }
    public int getYear() { return year; }
    public ItemStatus getStatus() { return status; }
    public String getBorrowerId() { return borrowerId; }
    public LocalDate getDueDate() { return dueDate; }
    public String getHeldFor() { return heldFor; }

    // ---- POLYMORPHISM: each subclass overrides these ----
    public abstract String getTypeName();
    public abstract int getLoanPeriodDays();
    @Override public abstract double getDailyFineRate();
    public abstract String getDisplaySummary();

    /** Default grace period; Book overrides it. */
    @Override public int getGraceDays() { return 0; }

    /** Default fine cap; subclasses override with their own cap. */
    public double getMaxFine() { return Double.MAX_VALUE; }

    /** Default fine algorithm (grace days, then daily rate up to a cap); Magazine overrides it. */
    @Override
    public double calculateFine(long daysOverdue) {
        long billable = Math.max(0, daysOverdue - getGraceDays());
        return Math.min(billable * getDailyFineRate(), getMaxFine());
    }

    // ---- Borrowable ----
    @Override public boolean isAvailable() { return status == ItemStatus.AVAILABLE; }

    public boolean canBorrow(String memberId) {
        return isAvailable() || (status == ItemStatus.RESERVED && memberId.equals(heldFor));
    }

    @Override
    public LocalDate borrow(String memberId, LocalDate today) {
        if (!canBorrow(memberId)) {
            throw new IllegalStateException("\"" + title + "\" is not available to " + memberId);
        }
        queue.remove(memberId);
        heldFor = null;
        status = ItemStatus.BORROWED;
        borrowerId = memberId;
        dueDate = today.plusDays(getLoanPeriodDays());
        return dueDate;
    }

    @Override
    public String returnItem() {
        if (status != ItemStatus.BORROWED) {
            throw new IllegalStateException("\"" + title + "\" is not on loan");
        }
        borrowerId = null;
        dueDate = null;
        heldFor = queue.isEmpty() ? null : queue.get(0);
        status = (heldFor == null) ? ItemStatus.AVAILABLE : ItemStatus.RESERVED;
        return heldFor;
    }

    // ---- Reservable ----
    @Override
    public int reserve(String memberId) {
        if (isAvailable()) throw new IllegalStateException("Item is available, borrow it instead");
        if (memberId.equals(borrowerId)) throw new IllegalStateException("You already have this item");
        if (queue.contains(memberId)) throw new IllegalStateException("Already in the queue");
        queue.add(memberId);
        return queue.size();
    }

    @Override
    public void cancelReservation(String memberId) {
        queue.remove(memberId);
        if (memberId.equals(heldFor)) {
            heldFor = queue.isEmpty() ? null : queue.get(0);
            if (heldFor == null) status = ItemStatus.AVAILABLE;
        }
    }

    @Override public List<String> getQueue() { return new ArrayList<>(queue); }

    public long daysOverdue(LocalDate today) {
        if (status != ItemStatus.BORROWED) return 0;
        return Math.max(0, ChronoUnit.DAYS.between(dueDate, today));
    }

    @Override
    public String toString() {
        return String.format("%-6s %-16s %-30s %-10s %s", id, getTypeName(), title, status, getDisplaySummary());
    }
}
