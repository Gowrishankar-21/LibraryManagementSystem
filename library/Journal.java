package library;

/** INHERITANCE: Journal extends LibraryItem. POLYMORPHISM: shorter loan, higher daily fine. */
public class Journal extends LibraryItem {
    private final String issn;
    private final int volume;
    private final int issue;

    public Journal(String id, String title, String publisher, int year, String issn, int volume, int issue) {
        super(id, title, publisher, year);
        this.issn = issn;
        this.volume = volume;
        this.issue = issue;
    }

    @Override public String getTypeName() { return "Journal"; }
    @Override public int getLoanPeriodDays() { return 7; }
    @Override public double getDailyFineRate() { return 2.00; }
    @Override public double getMaxFine() { return 40.00; }
    @Override public String getDisplaySummary() {
        return getCreator() + ", " + getYear() + ", vol. " + volume + " no. " + issue + ", ISSN " + issn;
    }
}
