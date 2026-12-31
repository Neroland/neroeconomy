package za.co.neroland.neroeconomy.trade;

import java.util.UUID;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.api.SystemAccountId;

/** The saved form of an account ({@code player:<uuid>}, {@code system:<name>}) and back. Pure Java. */
public final class Accounts {
    private Accounts() { }

    /** The account of a player, or of a company when {@code player} is a company's id. */
    public static AccountId of(UUID player) {
        return player == null ? null : CompanyAccountId.isCompany(player) ? new CompanyAccountId(player)
                : new PlayerAccountId(player);
    }

    /** The player behind an account, or null for a system account. */
    public static UUID player(AccountId account) {
        return account instanceof PlayerAccountId player ? player.playerId() : null;
    }

    /** The id behind the account of a player or a company, or null for any other account. */
    public static UUID id(AccountId account) {
        return account instanceof CompanyAccountId company ? company.id() : player(account);
    }

    /** Whether the account is a player's or a company's: the two that own orders, rules, shops and a vault. */
    public static boolean trader(AccountId account) {
        return account instanceof PlayerAccountId || account instanceof CompanyAccountId;
    }

    public static boolean system(AccountId account) { return account instanceof SystemAccountId; }

    /** The account a stored key names, or null when it names none this build knows. */
    public static AccountId parse(String key) {
        if (key == null) return null;
        int separator = key.indexOf(':');
        if (separator < 1) return null;
        String kind = key.substring(0, separator);
        String value = key.substring(separator + 1);
        if (SystemAccountId.KIND.equals(kind)) return SystemAccountId.parse(value);
        boolean company = CompanyAccountId.KIND.equals(kind);
        if (!company && !"player".equals(kind)) return null;
        try {
            UUID id = UUID.fromString(value);
            return company ? new CompanyAccountId(id) : new PlayerAccountId(id);
        }
        catch (IllegalArgumentException malformed) { return null; }
    }
}
