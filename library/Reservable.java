package library;

import java.util.List;

/** INTERFACE / ABSTRACTION: contract for anything that supports a reservation queue. */
public interface Reservable {
    int reserve(String memberId);
    void cancelReservation(String memberId);
    List<String> getQueue();
}
