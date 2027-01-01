package za.co.neroland.neroeconomy.shop;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * Who may do what with a block that belongs to a player or to a company: a Player Shop or an
 * Auto-Trader. Its owner row holds one id, a player's or a company's. A player's block answers to
 * that player alone; a company's answers to whoever has the role for it at this moment. Every
 * question is worked out from the store when it is asked and nothing is kept, so a dismissed
 * worker, a closed company or companies switched off on the server count at once.
 */
public final class OwnerAccess {
    /** The bits a menu syncs to its viewer, so that the screen shows what this player may do. */
    public static final int STOCK = 1;
    public static final int MANAGE = 2;
    public static final int RULES = 4;
    public static final int COMPANY = 8;
    public static final int TAKE_BACK = 16;
    /** The most companies a player is offered to hand a block to. */
    public static final int MOST_TARGETS = 16;

    private OwnerAccess() { }

    /** Whether {@code player} may do {@code what} with a block owned by {@code owner}. */
    public static boolean may(EconomyStore store, boolean companies, UUID owner, UUID player, CompanyPermission what) {
        if (store == null || owner == null || player == null) return false;
        if (!CompanyAccountId.isCompany(owner)) return owner.equals(player);
        return companies && store.companies().may(owner, player, what);
    }

    /** Everything {@link #may} says about one viewer, as bits. */
    public static int flags(EconomyStore store, boolean companies, UUID owner, UUID player) {
        int flags = 0;
        if (may(store, companies, owner, player, CompanyPermission.STOCK)) flags |= STOCK;
        if (may(store, companies, owner, player, CompanyPermission.SHOP)) flags |= MANAGE;
        if (may(store, companies, owner, player, CompanyPermission.TRADE)) flags |= RULES;
        if (owner != null && CompanyAccountId.isCompany(owner)) {
            flags |= COMPANY;
            if (may(store, companies, owner, player, CompanyPermission.OWN)) flags |= TAKE_BACK;
        }
        return flags;
    }

    /** The public name of the company that owns the block, or empty when a player or nobody does. */
    public static String companyName(EconomyStore store, UUID owner) {
        if (store == null || owner == null || !CompanyAccountId.isCompany(owner)) return "";
        Company company = store.companies().get(owner);
        return company == null ? "" : company.name();
    }

    /** The companies {@code player} may hand a block of their own to. */
    public static List<Company> targets(EconomyStore store, boolean companies, UUID owner, UUID player) {
        List<Company> out = new ArrayList<>();
        if (store == null || !companies || owner == null || !owner.equals(player)) return out;
        for (Company company : store.companies().worksFor(player))
            if (out.size() < MOST_TARGETS && company.may(player, CompanyPermission.SHOP)) out.add(company);
        return out;
    }

    /**
     * Whether {@code player} may spend {@code credits} for the block's owner: a player spends their own, a
     * manager what is left of the daily limit, and nobody the wages a company still owes.
     *
     * @param back credits that come back to the company's account first, such as the budget of the rule being replaced
     */
    public static CompanyResult maySpend(EconomyStore store, UUID owner, UUID player, long credits, long back, long now) {
        if (owner == null || !CompanyAccountId.isCompany(owner)) return CompanyResult.OK;
        Company company = store.companies().get(owner);
        if (company == null) return CompanyResult.NO_COMPANY;
        if (!company.may(player, CompanyPermission.TRADE)) return CompanyResult.NOT_ALLOWED;
        if (company.role(player) != CompanyRole.OWNER
                && credits > store.companies().dailyCreditsLeft(company, player, now)) return CompanyResult.DAILY_LIMIT;
        long balance = store.companies().balance(company);
        long free = Math.max(0L, balance > Long.MAX_VALUE - back ? Long.MAX_VALUE : balance + back)
                - company.owedTotal();
        return credits > Math.max(0L, free) ? CompanyResult.NO_CREDITS : CompanyResult.OK;
    }
}
