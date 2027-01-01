package za.co.neroland.neroeconomy.api;

import java.util.UUID;

/**
 * The account of a player company. A company's id is made by NeroEconomy when the company is founded and
 * is never a player's: {@link #isCompany(UUID)} tells the two apart without asking the store, so code
 * that keeps an owner or a seller as a bare UUID can hold either.
 *
 * <p>Another mod may pay such an account like any other. It never holds unvested credits, never gets a
 * starting balance and never goes below zero.
 */
public record CompanyAccountId(UUID id) implements AccountId {
    public static final String KIND = "company";
    /** Marks a company's id: these four bytes ("NECO") and UUID version 8, which no player id uses. */
    private static final long TAG = 0x4E45434FL;

    public CompanyAccountId {
        if (!isCompany(id)) throw new IllegalArgumentException("not a company id");
    }

    /** Whether {@code id} was made for a company. Player ids are version 3 or 4, so they never match. */
    public static boolean isCompany(UUID id) {
        return id != null && id.version() == 8 && id.variant() == 2 && (id.getMostSignificantBits() >>> 32) == TAG;
    }

    /** A company id carrying the random bits of {@code random}. */
    public static UUID idFrom(UUID random) {
        long most = TAG << 32 | (random.getMostSignificantBits() & 0xFFFF0FFFL) | 0x8000L;
        long least = (random.getLeastSignificantBits() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
        return new UUID(most, least);
    }

    @Override public String kind() { return KIND; }
    @Override public String value() { return id.toString(); }
}
