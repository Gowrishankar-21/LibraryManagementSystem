package library;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * ENCAPSULATION: member accounts and login sessions. Passwords are never stored,
 * only a salted PBKDF2 hash. The Member ID doubles as the login name and is the same
 * id used by LibraryService for loans and reservations.
 */
public class Accounts {
    private record Account(String memberId, String name, byte[] salt, byte[] hash) { }

    private static final int ITERATIONS = 120_000;
    private final Map<String, Account> byId = new HashMap<>();
    private final Map<String, String> sessions = new HashMap<>(); // token -> memberId
    private final SecureRandom rnd = new SecureRandom();

    /** Creates an account; throws IllegalArgumentException with a user-readable message. */
    public synchronized void register(String memberId, String name, String password) {
        String id = memberId == null ? "" : memberId.trim().toUpperCase();
        if (!id.matches("[A-Z0-9]{3,12}")) throw new IllegalArgumentException("Member ID must be 3 to 12 letters or digits");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Full name is required");
        if (password == null || password.length() < 8) throw new IllegalArgumentException("Password must be at least 8 characters");
        if (byId.containsKey(id)) throw new IllegalArgumentException("That Member ID is already taken");
        byte[] salt = new byte[16];
        rnd.nextBytes(salt);
        byId.put(id, new Account(id, name.trim(), salt, hash(password, salt)));
    }

    /** Returns a new session token, or throws if the credentials are wrong. */
    public synchronized String login(String memberId, String password) {
        Account a = byId.get(memberId == null ? "" : memberId.trim().toUpperCase());
        // Same message for unknown id and wrong password, so ids cannot be probed.
        if (a == null || password == null || !MessageDigest.isEqual(a.hash(), hash(password, a.salt()))) {
            throw new IllegalArgumentException("Wrong Member ID or password");
        }
        byte[] raw = new byte[32];
        rnd.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        sessions.put(token, a.memberId());
        return token;
    }

    public synchronized String memberFor(String token) { return token == null ? null : sessions.get(token); }
    public synchronized void logout(String token) { if (token != null) sessions.remove(token); }
    public synchronized String nameOf(String memberId) {
        Account a = byId.get(memberId);
        return a == null ? memberId : a.name();
    }

    private static byte[] hash(String password, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
