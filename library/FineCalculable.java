package library;

/** INTERFACE / ABSTRACTION: contract for overdue fine rules. */
public interface FineCalculable {
    int getGraceDays();
    double getDailyFineRate();
    double calculateFine(long daysOverdue);
}
