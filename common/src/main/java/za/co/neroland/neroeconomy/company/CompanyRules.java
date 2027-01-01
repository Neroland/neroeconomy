package za.co.neroland.neroeconomy.company;

import java.util.List;

/**
 * The server's settings for companies, as one value.
 *
 * @param enabled      off pauses every company: nothing is founded, paid or changed, and nothing is lost
 * @param foundingFee  what founding costs, to the Reserve
 * @param minCapital   the least a founder pays into the company
 * @param mostOwned    how many companies one player may own
 * @param mostWorked   how many companies one player may be on the staff of, the owned one included
 * @param mostStaff    how many staff one company may have
 * @param wageCap      the highest daily wage
 * @param blockedWords words no company name may contain
 */
public record CompanyRules(boolean enabled, long foundingFee, long minCapital, int mostOwned, int mostWorked,
        int mostStaff, long wageCap, List<String> blockedWords) {
    public static final long DAY = 86_400_000L;
    /** Every company has this many shares when it is founded. */
    public static final int SHARES = 1_000;
    /** How long co-founders can still pay in, from the founding, unless a profit share comes first. */
    public static final long FOUNDING_DAYS = 7L;
    /** Minutes online that earn a day's wage. */
    public static final int WAGE_MINUTES = 30;
    public static final long INVITE_DAYS = 7L;
    /** The owner is away: after this many days a vote for a new owner can be called. */
    public static final long VOTE_AFTER_DAYS = 30L;
    /** The owner is away: after this many days the company closes and pays out. */
    public static final long CLOSE_AFTER_DAYS = 90L;
    public static final long VOTE_DAYS = 3L;
    public static final int BOOK_DAYS = 30;
    public static final int VAULT_STACKS = 54;
    public static final int MOST_INVITES = 16;

    public CompanyRules { blockedWords = List.copyOf(blockedWords); }

    public static CompanyRules defaults() {
        return new CompanyRules(true, 1_000L, 2_000L, 1, 3, 16, 1_000L, List.of());
    }
}
