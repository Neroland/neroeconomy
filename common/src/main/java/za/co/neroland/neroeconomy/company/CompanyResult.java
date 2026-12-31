package za.co.neroland.neroeconomy.company;

/** How a company action ended. Every refusal has a sentence in the lang file. */
public enum CompanyResult {
    OK, DISABLED, NO_COMPANY, NOT_ALLOWED, BAD_NAME, NAME_TAKEN, TOO_LITTLE_CAPITAL, NO_CREDITS, OWNS_ENOUGH,
    WORKS_ENOUGH, STAFF_FULL, ALREADY_STAFF, NO_INVITE, FOUNDING_OVER, TOO_MUCH, TOO_LITTLE, WAGES_FIRST,
    OWNER_MUST_HAND_OVER, OWNER_NOT_AWAY, VOTE_RUNNING, NO_VOTE, NO_SHARES, DAILY_LIMIT, VAULT_FULL, CLOSING,
    FAILED;

    public boolean ok() { return this == OK; }

    public String key() { return "message.neroeconomy.company." + name().toLowerCase(java.util.Locale.ROOT); }
}
