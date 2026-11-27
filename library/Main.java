package library;

import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

/** Console entry point: menu loop (input events) + subscribed event listeners (domain events). */
public class Main {
    public static void main(String[] args) {
        EventBus bus = new EventBus();
        LibraryService lib = new LibraryService(bus);
        seed(lib);

        // Domain-event handling: print every event; extra listener just for overdue items.
        bus.subscribeAll(e -> System.out.println("  [EVENT] " + e.type() + ": " + e.message()));
        bus.subscribe(EventType.ITEM_OVERDUE, e -> System.out.println("  [ALERT] Send overdue notice to " + e.memberId()));

        Scanner in = new Scanner(System.in);
        while (true) {
            System.out.println("\n=== Library Desk (date " + lib.getToday() + ") ===");
            System.out.println("1 Catalog  2 Search  3 Borrow  4 Return  5 Reserve  6 Cancel reservation");
            System.out.println("7 Loans & fines  8 Advance days  9 Fine calculator  0 Exit");
            String choice = ask(in, "Choose");
            try {
                switch (choice) {
                    case "1" -> lib.allItems().forEach(System.out::println);
                    case "2" -> lib.search(ask(in, "Text (blank = all)"), ask(in, "Type (Book/Journal/Magazine/DigitalResource, blank = all)"))
                                   .forEach(System.out::println);
                    case "3" -> lib.borrow(ask(in, "Item id"), ask(in, "Member id"));
                    case "4" -> lib.returnItem(ask(in, "Item id"));
                    case "5" -> lib.reserve(ask(in, "Item id"), ask(in, "Member id"));
                    case "6" -> lib.cancelReservation(ask(in, "Item id"), ask(in, "Member id"));
                    case "7" -> showLoans(lib);
                    case "8" -> lib.setToday(lib.getToday().plusDays(Long.parseLong(ask(in, "Days"))));
                    case "9" -> fineTable(lib, Long.parseLong(ask(in, "Days overdue")));
                    case "0" -> { System.out.println("Goodbye."); return; }
                    default -> System.out.println("Unknown option.");
                }
            } catch (IllegalStateException | IllegalArgumentException ex) {
                System.out.println("  Error: " + ex.getMessage());
            }
        }
    }

    private static String ask(Scanner in, String prompt) {
        System.out.print(prompt + ": ");
        return in.hasNextLine() ? in.nextLine().trim() : "0";
    }

    private static void showLoans(LibraryService lib) {
        List<Loan> active = lib.activeLoans();
        if (active.isEmpty()) { System.out.println("Nothing is on loan."); return; }
        System.out.printf("%-6s %-8s %-12s %-10s%n", "Item", "Member", "Due", "Fine now");
        for (Loan l : active) {
            System.out.printf("%-6s %-8s %-12s $%.2f%n", l.getItemId(), l.getMemberId(), l.getDueOn(), lib.currentFine(l));
        }
    }

    /** POLYMORPHISM demo: same call, different result per resource type. */
    private static void fineTable(LibraryService lib, long days) {
        for (LibraryItem item : lib.allItems()) {
            System.out.printf("%-6s %-16s loan %2d d, grace %d d -> fine for %d days late: $%.2f%n",
                item.getId(), item.getTypeName(), item.getLoanPeriodDays(), item.getGraceDays(),
                days, item.calculateFine(days));
        }
    }

    static void seed(LibraryService lib) {
        lib.addItem(new Book(lib.nextId("BK"), "Introduction to Algorithms", "Cormen et al.", 2022, "9780262046305", "4th"));
        lib.addItem(new Book(lib.nextId("BK"), "Database System Concepts", "Silberschatz et al.", 2019, "9780078022159", "7th"));
        lib.addItem(new Journal(lib.nextId("JR"), "Journal of the ACM", "ACM", 2024, "0004-5411", 71, 3));
        lib.addItem(new Magazine(lib.nextId("MG"), "Scientific American", "Springer Nature", 2026, LocalDate.of(2026, 10, 1), "Monthly"));
        lib.addItem(new DigitalResource(lib.nextId("DR"), "IEEE Xplore Access", "IEEE", 2026,
            "https://ieeexplore.ieee.org", "PDF", "Campus site license"));
        // Demo: a loan made 20 days ago so overdue fines can be seen immediately.
        LocalDate real = lib.getToday();
        lib.setToday(real.minusDays(20));
        lib.borrow("BK001", "S102");
        lib.borrow("MG004", "S103");
        lib.setToday(real);
    }
}
