package library;

import java.time.LocalDate;

/** INTERFACE / ABSTRACTION: contract for anything that can be lent out. */
public interface Borrowable {
    boolean isAvailable();
    LocalDate borrow(String memberId, LocalDate today);
    /** Returns the memberId now first in the reservation queue, or null. */
    String returnItem();
}
