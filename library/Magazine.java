package library;

import java.time.LocalDate;

/** INHERITANCE: Magazine extends LibraryItem. POLYMORPHISM: overrides calculateFine() itself. */
public class Magazine extends LibraryItem {
    private final LocalDate issueDate;
    private final String frequency;

    public Magazine(String id, String title, String publisher, int year, LocalDate issueDate, String frequency) {
        super(id, title, publisher, year);
        this.issueDate = issueDate;
        this.frequency = frequency;
    }

    @Override public String getTypeName() { return "Magazine"; }
    @Override public int getLoanPeriodDays() { return 3; }
    @Override public double getDailyFineRate() { return 0.50; }
    @Override public double getMaxFine() { return 10.00; }

    /** Flat $1.00 for the first late day, then the daily rate. */
    @Override
    public double calculateFine(long daysOverdue) {
        if (daysOverdue <= 0) return 0;
        return Math.min(1.00 + (daysOverdue - 1) * getDailyFineRate(), getMaxFine());
    }

    @Override public String getDisplaySummary() {
        return getCreator() + ", issue " + issueDate + ", " + frequency;
    }
}
