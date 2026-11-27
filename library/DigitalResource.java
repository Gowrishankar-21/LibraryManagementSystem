package library;

/** INHERITANCE: DigitalResource extends LibraryItem. POLYMORPHISM: short loan, small capped fine. */
public class DigitalResource extends LibraryItem {
    private final String accessUrl;
    private final String fileFormat;
    private final String licenseType;

    public DigitalResource(String id, String title, String provider, int year,
                           String accessUrl, String fileFormat, String licenseType) {
        super(id, title, provider, year);
        this.accessUrl = accessUrl;
        this.fileFormat = fileFormat;
        this.licenseType = licenseType;
    }

    @Override public String getTypeName() { return "DigitalResource"; }
    @Override public int getLoanPeriodDays() { return 7; }
    @Override public double getDailyFineRate() { return 0.25; }
    @Override public double getMaxFine() { return 5.00; }
    @Override public String getDisplaySummary() {
        return getCreator() + ", " + fileFormat + ", " + licenseType + ", " + accessUrl;
    }
}
