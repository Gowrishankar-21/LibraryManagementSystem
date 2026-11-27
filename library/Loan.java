package library;

import java.time.LocalDate;

/** ENCAPSULATION: loan record; mutated only through close() and markNotified(). */
public class Loan {
    private final String itemId;
    private final String memberId;
    private final LocalDate borrowedOn;
    private final LocalDate dueOn;
    private LocalDate returnedOn;
    private double fine;
    private boolean overdueNotified;

    public Loan(String itemId, String memberId, LocalDate borrowedOn, LocalDate dueOn) {
        this.itemId = itemId;
        this.memberId = memberId;
        this.borrowedOn = borrowedOn;
        this.dueOn = dueOn;
    }

    void close(LocalDate returnedOn, double fine) { this.returnedOn = returnedOn; this.fine = fine; }
    void markNotified() { this.overdueNotified = true; }

    public String getItemId() { return itemId; }
    public String getMemberId() { return memberId; }
    public LocalDate getBorrowedOn() { return borrowedOn; }
    public LocalDate getDueOn() { return dueOn; }
    public LocalDate getReturnedOn() { return returnedOn; }
    public double getFine() { return fine; }
    public boolean isActive() { return returnedOn == null; }
    public boolean isOverdueNotified() { return overdueNotified; }
}
