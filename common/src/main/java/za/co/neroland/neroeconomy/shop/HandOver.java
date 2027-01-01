package za.co.neroland.neroeconomy.shop;

import java.util.UUID;

import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.trade.TradeEnv;
import za.co.neroland.neroeconomy.trader.AutoTraderSection;
import za.co.neroland.neroeconomy.trader.TraderRules;

/**
 * A Player Shop or an Auto-Trader changes hands between a player and a company. The player gives
 * their own block to a company in which they may run shops; only an owner of the company may make
 * a company's block their own. Goods are never moved: a shop's stock stays in its one listing,
 * which is rewritten for the new owner in the same step as the owner row.
 */
public final class HandOver {
    private HandOver() { }

    /**
     * Hands over the shop recorded at {@code location}.
     *
     * @param to the company that takes it, or {@code player} to take it back from a company
     */
    public static CompanyResult shop(EconomyStore store, boolean companies, String location, UUID player, UUID to) {
        UUID from = store.shopOwners().owner(location);
        CompanyResult may = check(store, companies, from, player, to);
        if (may != CompanyResult.OK) return may;
        if (!store.shopOwners().transferAt(location, to)) return CompanyResult.FAILED;
        store.market().transferShopsAt(location, from, to);
        return CompanyResult.OK;
    }

    /**
     * Hands over the Auto-Trader recorded at {@code location}. Its rule ends first: the budget goes back to
     * whoever paid it and listed goods return to the slots. What is in the slots stays there.
     */
    public static CompanyResult trader(EconomyStore store, boolean companies, TradeEnv env, String location, UUID player,
            UUID to) {
        UUID from = store.autoTraders().owner(location);
        CompanyResult may = check(store, companies, from, player, to);
        if (may != CompanyResult.OK) return may;
        if (store.autoTraders().count(to) >= AutoTraderSection.MAX_PER_OWNER) return CompanyResult.TOO_MUCH;
        for (var rule : store.rules().boundTo(TraderRules.binding(location)))
            if (!store.rules().delete(env, rule.owner(), rule.id()).ok()) return CompanyResult.FAILED;
        return store.autoTraders().claim(location, to) ? CompanyResult.OK : CompanyResult.FAILED;
    }

    private static CompanyResult check(EconomyStore store, boolean companies, UUID from, UUID player, UUID to) {
        if (!companies) return CompanyResult.DISABLED;
        if (from == null || player == null || to == null || from.equals(to)) return CompanyResult.FAILED;
        if (CompanyAccountId.isCompany(from)) {
            // Out of a company only to the person asking, and only when the company is theirs to run.
            if (!to.equals(player)) return CompanyResult.NOT_ALLOWED;
            return OwnerAccess.may(store, true, from, player, CompanyPermission.OWN) ? CompanyResult.OK
                    : CompanyResult.NOT_ALLOWED;
        }
        if (!from.equals(player)) return CompanyResult.NOT_ALLOWED;
        if (!CompanyAccountId.isCompany(to) || store.companies().get(to) == null) return CompanyResult.NO_COMPANY;
        return OwnerAccess.may(store, true, to, player, CompanyPermission.SHOP) ? CompanyResult.OK
                : CompanyResult.NOT_ALLOWED;
    }
}
