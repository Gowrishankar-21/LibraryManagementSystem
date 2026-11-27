package library;

/** INHERITANCE: Book extends LibraryItem. POLYMORPHISM: overrides loan/fine rules. */
public class Book extends LibraryItem {
    private final String isbn;
    private final String edition;

    public Book(String id, String title, String author, int year, String isbn, String edition) {
        super(id, title, author, year);
        this.isbn = isbn;
        this.edition = edition;
    }

    @Override public String getTypeName() { return "Book"; }
    @Override public int getLoanPeriodDays() { return 14; }
    @Override public int getGraceDays() { return 1; }
    @Override public double getDailyFineRate() { return 1.00; }
    @Override public double getMaxFine() { return 30.00; }
    @Override public String getDisplaySummary() {
        return getCreator() + ", " + getYear() + ", ISBN " + isbn + ", " + edition + " ed.";
    }
}
