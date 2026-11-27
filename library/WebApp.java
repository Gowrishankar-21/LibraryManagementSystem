package library;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

/**
 * Multi-page web front end using only the JDK (com.sun.net.httpserver).
 * Pages: /catalog, /loans, /fines, /add, /activity (shared nav bar).
 * Reuses the OOP domain model: LibraryItem hierarchy, interfaces, EventBus, LibraryService.
 * Each HTML form submit is a UI event that maps to a service call, which publishes domain events.
 */
public class WebApp {
    private static final EventBus bus = new EventBus();
    private static final LibraryService lib = new LibraryService(bus);
    private static final Accounts accounts = new Accounts();
    private static final LinkedList<String> log = new LinkedList<>();
    private static String flash = "";

    private static final String[][] PAGES = {
        {"/catalog", "Catalog"}, {"/loans", "Loans"}, {"/fines", "Fines"}, {"/add", "Add item"}, {"/activity", "Activity"}
    };
    private static final Set<String> ACTIONS = Set.of("/borrow", "/return", "/reserve", "/cancel", "/advance", "/add-item");

    public static void main(String[] args) throws IOException {
        Main.seed(lib);
        // Demo accounts matching the seeded loans (password: demo1234). Remove for production.
        for (String id : List.of("S101", "S102", "S103")) accounts.register(id, "Demo Member " + id, "demo1234");
        // Domain-event listener: keep a recent activity log for the Activity page.
        bus.subscribeAll(e -> { log.addFirst(lib.getToday() + ": " + e.message()); if (log.size() > 30) log.removeLast(); });
        // Render (and most hosts) provide the port in the PORT environment variable.
        String envPort = System.getenv("PORT");
        int port = args.length > 0 ? Integer.parseInt(args[0]) : (envPort != null ? Integer.parseInt(envPort) : 8080);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", WebApp::handle);
        server.start();
        System.out.println("Library Desk running at http://localhost:" + port);
    }

    // ---------- routing ----------
    private static synchronized void handle(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            Map<String, String> p = new HashMap<>();
            parse(ex.getRequestURI().getRawQuery(), p);
            boolean post = "POST".equals(ex.getRequestMethod());
            if (post) parse(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8), p);
            if (path.equals("/login") || path.equals("/register") || path.equals("/logout")) {
                authRoutes(ex, path, post, p);
                return;
            }
            String member = accounts.memberFor(cookie(ex, "sid")); // identity comes from the session, never from the URL
            if (member == null) { redirect(ex, "/login"); return; }

            if (post && ACTIONS.contains(path)) { // form submit -> service call -> redirect to the page it came from
                String back = g(p, "back", "/catalog");
                if (!back.matches("/[a-z]*")) back = "/catalog";
                try { act(path, p, member); } catch (RuntimeException e) { flash = e.getMessage(); }
                ex.getResponseHeaders().set("Location", back + "?member=" + URLEncoder.encode(member, StandardCharsets.UTF_8));
                ex.sendResponseHeaders(303, -1);
                ex.close();
                return;
            }
            String cur = path.equals("/") ? "/catalog" : path;
            String body = switch (cur) {
                case "/catalog" -> catalogPage(p, member);
                case "/loans" -> loansPage(member);
                case "/fines" -> finesPage(p, member);
                case "/add" -> addPage(member);
                case "/activity" -> activityPage();
                default -> null;
            };
            send(ex, body == null ? 404 : 200, body == null ? "<h1>Page not found</h1><a href='/catalog'>Back to catalog</a>" : layout(cur, member, body));
        } catch (RuntimeException e) {
            send(ex, 500, "Server error: " + esc(e.toString()));
        }
    }

    // ---------- authentication ----------
    private static void authRoutes(HttpExchange ex, String path, boolean post, Map<String, String> p) throws IOException {
        if (path.equals("/logout")) {
            if (post) accounts.logout(cookie(ex, "sid"));
            ex.getResponseHeaders().add("Set-Cookie", "sid=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
            redirect(ex, post ? "/login" : "/catalog");
            return;
        }
        boolean reg = path.equals("/register");
        if (!post) { send(ex, 200, authPage(reg, "", "", "")); return; }
        String member = g(p, "member"), name = g(p, "name"), password = p.getOrDefault("password", "");
        try {
            if (reg) {
                if (!password.equals(p.getOrDefault("confirm", ""))) throw new IllegalArgumentException("Passwords do not match");
                accounts.register(member, name, password);
            }
            String token = accounts.login(member, password);
            String secure = "https".equals(ex.getRequestHeaders().getFirst("X-Forwarded-Proto")) ? "; Secure" : "";
            ex.getResponseHeaders().add("Set-Cookie", "sid=" + token + "; Path=/; HttpOnly; SameSite=Lax" + secure);
            redirect(ex, "/catalog");
        } catch (IllegalArgumentException e) {
            send(ex, 400, authPage(reg, e.getMessage(), member, name));
        }
    }

    private static String cookie(HttpExchange ex, String key) {
        String header = ex.getRequestHeaders().getFirst("Cookie");
        if (header == null) return null;
        for (String part : header.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length == 2 && kv[0].equals(key)) return kv[1];
        }
        return null;
    }

    private static void redirect(HttpExchange ex, String to) throws IOException {
        ex.getResponseHeaders().set("Location", to);
        ex.sendResponseHeaders(303, -1);
        ex.close();
    }

    /** Login / create-account page. Browser JavaScript gives instant feedback; the server re-checks everything. */
    private static String authPage(boolean reg, String error, String member, String name) {
        String title = reg ? "Create account" : "Log in";
        StringBuilder h = new StringBuilder("<!DOCTYPE html><html lang=en><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'><title>" + title + " | Library Desk</title>"
                + "<link rel=icon href=\"" + FAVICON + "\"><style>" + CSS + "</style></head><body><main class=authbox>"
                + "<div class=brand>" + LOGO + "<h1>Library Desk</h1></div><h2>" + title + "</h2>");
        if (!error.isEmpty()) h.append("<p class=err role=alert>").append(esc(error)).append("</p>");
        h.append("<form method=post action=").append(reg ? "/register" : "/login").append(" class='authform' autocomplete=on novalidate>");
        if (reg) h.append("<label>Full name<input name=name autocomplete=name required value='").append(esc(name)).append("'></label>");
        h.append("<label>Member ID<input name=member autocomplete=username required maxlength=12 value='").append(esc(member)).append("'>")
         .append(reg ? "<small id=idhint>3 to 12 letters or digits, for example S104</small>" : "").append("</label>")
         .append("<label>Password<input name=password type=password required autocomplete=")
         .append(reg ? "new-password" : "current-password").append("></label>");
        if (reg) h.append("<meter id=meter min=0 max=5 value=0></meter><small id=pwhint>At least 8 characters</small>"
                + "<label>Confirm password<input name=confirm type=password required autocomplete=new-password></label>"
                + "<small id=samehint></small>");
        h.append("<label class=check><input type=checkbox id=show> Show password</label>")
         .append("<button class=primary type=submit>").append(title).append("</button></form><p>")
         .append(reg ? "Already have an account? <a href=/login>Log in</a>" : "New here? <a href=/register>Create an account</a>")
         .append(reg ? "" : "<br><small>Demo: S101 / demo1234</small>")
         .append("</p><script>").append(AUTH_JS).append("</script></main></body></html>");
        return h.toString();
    }

    private static void send(HttpExchange ex, int code, String html) throws IOException {
        byte[] out = html.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(code, out.length);
        try (OutputStream o = ex.getResponseBody()) { o.write(out); }
    }

    private static void act(String path, Map<String, String> p, String member) {
        String item = g(p, "item");
        switch (path) {
            case "/borrow" -> lib.borrow(item, member);
            case "/return" -> lib.returnItem(item);
            case "/reserve" -> lib.reserve(item, member);
            case "/cancel" -> lib.cancelReservation(item, member);
            case "/advance" -> lib.setToday(lib.getToday().plusDays(Long.parseLong(g(p, "days", "0"))));
            case "/add-item" -> addItem(p);
            default -> throw new IllegalArgumentException("Unknown action");
        }
    }

    /** The chosen type picks the subclass; the rest of the app only sees a LibraryItem. */
    private static void addItem(Map<String, String> p) {
        String title = g(p, "title"), creator = g(p, "creator");
        if (title.isBlank()) throw new IllegalArgumentException("Title is required");
        int year = Integer.parseInt(g(p, "year", "2026"));
        LibraryItem item = switch (g(p, "type")) {
            case "Book" -> new Book(lib.nextId("BK"), title, creator, year, g(p, "isbn"), g(p, "edition", "1st"));
            case "Journal" -> new Journal(lib.nextId("JR"), title, creator, year, g(p, "issn"),
                    Integer.parseInt(g(p, "volume", "1")), Integer.parseInt(g(p, "issue", "1")));
            case "Magazine" -> new Magazine(lib.nextId("MG"), title, creator, year,
                    LocalDate.parse(g(p, "issueDate", lib.getToday().toString())), g(p, "frequency", "Monthly"));
            case "DigitalResource" -> new DigitalResource(lib.nextId("DR"), title, creator, year,
                    g(p, "url"), g(p, "format"), g(p, "license"));
            default -> throw new IllegalArgumentException("Unknown type");
        };
        lib.addItem(item);
    }

    // ---------- shared layout (header, nav, member switch, date control) ----------
    private static String layout(String cur, String member, String body) {
        StringBuilder h = new StringBuilder("<!DOCTYPE html><html lang=en><head><meta charset=utf-8>"
                + "<meta name=viewport content='width=device-width,initial-scale=1'><title>Library Desk</title><link rel=icon href=\"" + FAVICON + "\"><style>" + CSS
                + "</style></head><body><header><div class=brand>" + LOGO + "<h1>Library Desk</h1></div><nav>");
        for (String[] pg : PAGES)
            h.append("<a href='").append(pg[0]).append("?member=").append(enc(member)).append("'")
                    .append(pg[0].equals(cur) ? " class=on" : "").append(">").append(pg[1]).append("</a>");
        h.append("</nav><div class=bar><form method=post action=/logout class=inline>Signed in as <b>")
                .append(esc(accounts.nameOf(member))).append("</b> (").append(esc(member)).append(") <button>Log out</button></form>")
                .append("<form method=post action=/advance>").append(hid(member, cur))
                .append("<label>Date ").append(lib.getToday()).append(" | advance days <input name=days type=number min=0 value=1></label> <button>Advance</button></form></div></header><main>");
        if (!flash.isEmpty()) { h.append("<p class=err>").append(esc(flash)).append("</p>"); flash = ""; }
        return h.append(body).append("</main></body></html>").toString();
    }

    // ---------- pages ----------
    private static String catalogPage(Map<String, String> p, String member) {
        String q = g(p, "q"), type = g(p, "type");
        long available = lib.allItems().stream().filter(LibraryItem::isAvailable).count();
        long overdue = lib.activeLoans().stream().filter(l -> lib.getItem(l.getItemId()).daysOverdue(lib.getToday()) > 0).count();
        StringBuilder h = new StringBuilder("<h2>Catalog</h2><p class=stats>" + lib.allItems().size() + " items | " + available
                + " available | " + lib.activeLoans().size() + " on loan | " + overdue + " overdue</p>"
                + "<form action=/catalog class=bar><input type=hidden name=member value='" + esc(member) + "'>"
                + "<input name=q placeholder='Search title or author' value='" + esc(q) + "'><select name=type><option value=''>All types</option>");
        for (String t : List.of("Book", "Journal", "Magazine", "DigitalResource"))
            h.append("<option").append(t.equals(type) ? " selected" : "").append(">").append(t).append("</option>");
        h.append("</select><button>Search</button></form><div class=grid>");
        List<LibraryItem> found = lib.search(q, type);
        for (LibraryItem i : found) h.append(card(i, member));
        if (found.isEmpty()) h.append("<p>No items match.</p>");
        return h.append("</div>").toString();
    }

    private static String card(LibraryItem i, String member) {
        List<String> queue = i.getQueue();
        boolean mine = queue.contains(member);
        StringBuilder b = new StringBuilder("<article class=card><small>").append(i.getTypeName()).append(" | ").append(i.getId())
                .append("</small><h3>").append(esc(i.getTitle())).append("</h3><p>").append(esc(i.getDisplaySummary()))
                .append("</p><p><span class=badge>").append(i.getStatus()).append("</span> loan ").append(i.getLoanPeriodDays()).append(" days</p>");
        if (i.getStatus() == ItemStatus.BORROWED) b.append("<p>Due ").append(i.getDueDate()).append(" (").append(esc(i.getBorrowerId())).append(")</p>");
        if (i.getHeldFor() != null) b.append("<p>Held for ").append(esc(i.getHeldFor())).append("</p>");
        if (!queue.isEmpty()) b.append("<p>Queue: ").append(esc(String.join(", ", queue))).append("</p>");
        if (i.canBorrow(member)) b.append(btn("/borrow", i.getId(), member, "Borrow", "/catalog"));
        if (i.getStatus() == ItemStatus.BORROWED) b.append(btn("/return", i.getId(), member, "Return", "/catalog"));
        if (!i.isAvailable() && !i.canBorrow(member) && !mine && !member.equals(i.getBorrowerId()))
            b.append(btn("/reserve", i.getId(), member, "Reserve", "/catalog"));
        if (mine) b.append(btn("/cancel", i.getId(), member, "Cancel reservation", "/catalog"));
        return b.append("</article>").toString();
    }

    private static String loansPage(String member) {
        StringBuilder h = new StringBuilder("<h2>Loans and fines</h2><div class=wrap><table><tr><th>Item</th><th>Member</th><th>Due</th><th>Days late</th><th>Fine now</th><th></th></tr>");
        List<Loan> active = lib.activeLoans();
        for (Loan l : active) {
            LibraryItem i = lib.getItem(l.getItemId());
            h.append("<tr><td>").append(esc(i.getTitle())).append("</td><td>").append(esc(l.getMemberId())).append("</td><td>")
                    .append(l.getDueOn()).append("</td><td>").append(i.daysOverdue(lib.getToday())).append("</td><td>")
                    .append(String.format("$%.2f", lib.currentFine(l))).append("</td><td>")
                    .append(btn("/return", l.getItemId(), member, "Return", "/loans")).append("</td></tr>");
        }
        if (active.isEmpty()) h.append("<tr><td colspan=6>Nothing is on loan.</td></tr>");
        return h.append("</table></div><p>Use Advance days in the header to see fines grow.</p>").toString();
    }

    private static String finesPage(Map<String, String> p, String member) {
        String fd = g(p, "fd", "5");
        long days = Long.parseLong(fd.matches("\\d+") ? fd : "5");
        StringBuilder h = new StringBuilder("<h2>Fine calculator</h2><form action=/fines class=bar><input type=hidden name=member value='" + esc(member)
                + "'><label>Days overdue <input name=fd type=number min=0 value=" + days + "></label><button>Calculate</button></form>"
                + "<div class=wrap><table><tr><th>Item</th><th>Type</th><th>Loan days</th><th>Grace</th><th>Fine</th></tr>");
        for (LibraryItem i : lib.allItems()) // polymorphic calls: each subclass applies its own rules
            h.append("<tr><td>").append(esc(i.getTitle())).append("</td><td>").append(i.getTypeName()).append("</td><td>")
                    .append(i.getLoanPeriodDays()).append("</td><td>").append(i.getGraceDays()).append("</td><td>")
                    .append(String.format("$%.2f", i.calculateFine(days))).append("</td></tr>");
        return h.append("</table></div>").toString();
    }

    private static String addPage(String member) {
        return "<h2>Add item</h2><p>Fill the fields that match the chosen type.</p><form method=post action=/add-item class=form>" + hid(member, "/catalog")
                + "<label>Type<select name=type><option>Book</option><option>Journal</option><option>Magazine</option><option>DigitalResource</option></select></label>"
                + "<label>Title<input name=title required></label><label>Author or publisher<input name=creator></label>"
                + "<label>Year<input name=year type=number value=2026></label>"
                + "<label>ISBN (Book)<input name=isbn></label><label>Edition (Book)<input name=edition></label>"
                + "<label>ISSN (Journal)<input name=issn></label><label>Volume (Journal)<input name=volume type=number></label>"
                + "<label>Issue (Journal)<input name=issue type=number></label>"
                + "<label>Issue date (Magazine)<input name=issueDate type=date></label><label>Frequency (Magazine)<input name=frequency></label>"
                + "<label>Access URL (Digital)<input name=url></label><label>File format (Digital)<input name=format></label>"
                + "<label>License type (Digital)<input name=license></label><button>Add to catalog</button></form>";
    }

    private static String activityPage() {
        StringBuilder h = new StringBuilder("<h2>Activity</h2><ul>");
        for (String l : log) h.append("<li>").append(esc(l)).append("</li>");
        if (log.isEmpty()) h.append("<li>Nothing has happened yet.</li>");
        return h.append("</ul>").toString();
    }

    // ---------- helpers ----------
    private static String btn(String action, String item, String member, String label, String back) {
        return "<form method=post action=" + action + " class=inline>" + hid(member, back)
                + "<input type=hidden name=item value='" + esc(item) + "'><button>" + label + "</button></form>";
    }
    private static String hid(String member, String back) {
        return "<input type=hidden name=member value='" + esc(member) + "'><input type=hidden name=back value='" + esc(back) + "'>";
    }
    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }
    private static String g(Map<String, String> p, String k) { return p.getOrDefault(k, "").trim(); }
    private static String g(Map<String, String> p, String k, String def) { String v = g(p, k); return v.isEmpty() ? def : v; }
    private static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;").replace("\"", "&quot;");
    }
    private static void parse(String s, Map<String, String> out) {
        if (s == null || s.isEmpty()) return;
        for (String pair : s.split("&")) {
            int i = pair.indexOf('=');
            String k = URLDecoder.decode(i < 0 ? pair : pair.substring(0, i), StandardCharsets.UTF_8);
            String v = i < 0 ? "" : URLDecoder.decode(pair.substring(i + 1), StandardCharsets.UTF_8);
            out.put(k, v);
        }
    }

    private static final String BOOK_PATH = "M7 9h9c1.1 0 2 .9 2 2v15c0-1.1-.9-2-2-2H7zM29 9h-9c-1.1 0-2 .9-2 2v15c0-1.1.9-2 2-2h9z";
    /** Logo: open book on a green tile (inline SVG, so no image file is needed). */
    private static final String LOGO = "<svg class=logo width=40 height=40 viewBox='0 0 36 36' role=img aria-label='Library Desk logo'>"
            + "<rect width=36 height=36 rx=8 fill='#0f6b5c'/><path d='" + BOOK_PATH + "' fill='#fff'/></svg>";
    private static final String FAVICON = "data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 36 36'%3E"
            + "%3Crect width='36' height='36' rx='8' fill='%230f6b5c'/%3E%3Cpath d='" + BOOK_PATH + "' fill='white'/%3E%3C/svg%3E";

    /** Client-side JavaScript for the login and create-account pages (no libraries). */
    private static final String AUTH_JS = """
        (function(){
          var f=document.querySelector('form.authform'), go=f.querySelector('button.primary');
          var id=f.elements.member, pw=f.elements.password, cf=f.elements.confirm, nm=f.elements.name;
          var show=document.getElementById('show');
          show.addEventListener('change',function(){
            pw.type=show.checked?'text':'password'; if(cf) cf.type=pw.type;
          });
          function strength(s){
            var n=0;
            if(s.length>=8)n++; if(s.length>=12)n++;
            if(/[a-z]/.test(s)&&/[A-Z]/.test(s))n++;
            if(/[0-9]/.test(s))n++; if(/[^A-Za-z0-9]/.test(s))n++;
            return n;
          }
          function mark(el,ok,text){ el.textContent=text; el.className=ok?'':'bad'; }
          function validate(){
            var ok=id.value.trim().length>0 && pw.value.length>0;
            if(cf){
              var idOk=/^[A-Za-z0-9]{3,12}$/.test(id.value.trim());
              var pwOk=pw.value.length>=8;
              var same=cf.value===pw.value;
              var labels=['Too short','Weak','Fair','Good','Strong','Very strong'];
              document.getElementById('meter').value=strength(pw.value);
              if(id.value) mark(document.getElementById('idhint'),idOk,idOk?'Member ID looks good':'Use 3 to 12 letters or digits only');
              mark(document.getElementById('pwhint'),pwOk,pw.value?(pwOk?'Strength: '+labels[strength(pw.value)]:'At least 8 characters'):'At least 8 characters');
              mark(document.getElementById('samehint'),same||!cf.value,cf.value&&!same?'Passwords do not match':'');
              ok=idOk&&pwOk&&same&&nm.value.trim().length>0;
            }
            go.disabled=!ok;
          }
          f.addEventListener('input',validate);
          f.addEventListener('submit',function(e){ validate(); if(go.disabled) e.preventDefault(); });
          validate();
        })();
        """;

    private static final String CSS = """
        :root{--bg:#eef1f4;--card:#fff;--ink:#16222b;--line:#d3dce2;--acc:#0f6b5c;color-scheme:light dark}
        @media(prefers-color-scheme:dark){:root{--bg:#12181d;--card:#1b232a;--ink:#e6ecef;--line:#2c3943;--acc:#4fb7a3}}
        body{margin:0;background:var(--bg);color:var(--ink);font:15px/1.5 system-ui,sans-serif}
        header,main{max-width:1000px;margin:0 auto;padding:0 16px}main{padding-bottom:40px}
        h1{font-family:Georgia,serif;margin:14px 0 6px}.brand{display:flex;align-items:center;gap:10px}.logo{flex:none}nav{display:flex;gap:4px;overflow-x:auto;border-bottom:1px solid var(--line)}
        nav a{padding:8px 14px;color:var(--ink);text-decoration:none;border-bottom:3px solid transparent;white-space:nowrap}
        nav a.on{border-color:var(--acc);color:var(--acc);font-weight:600}
        .bar{display:flex;flex-wrap:wrap;gap:10px;align-items:end;margin:10px 0}
        input,select,button{font:inherit;padding:6px 8px;border:1px solid var(--line);border-radius:6px;background:var(--card);color:var(--ink)}
        button{cursor:pointer;background:var(--acc);color:#fff;border-color:var(--acc)}
        .grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:12px}
        .card{background:var(--card);border:1px solid var(--line);border-left:6px solid var(--acc);border-radius:6px;padding:10px}
        .card h3{margin:2px 0}.badge{border:1px solid var(--acc);border-radius:10px;padding:0 8px;font-size:12px}
        .inline{display:inline-block;margin:4px 4px 0 0}.err{background:#b3322e;color:#fff;padding:8px;border-radius:6px}
        .wrap{overflow-x:auto}table{border-collapse:collapse;width:100%;min-width:520px}th,td{text-align:left;padding:6px;border-bottom:1px solid var(--line)}
        .authbox{max-width:380px;margin:40px auto}.authform{display:flex;flex-direction:column;gap:10px}.check{flex-direction:row;align-items:center;gap:6px}
        .authform small{opacity:.75}.authform small.bad{color:#b3322e;opacity:1}.authform button.primary:disabled{opacity:.5;cursor:not-allowed}meter{width:100%}
        .form{display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:10px}label{display:flex;flex-direction:column;font-size:13px;gap:2px}
        """;
}
