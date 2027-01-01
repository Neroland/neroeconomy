package za.co.neroland.neroeconomy.hub;

import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.shop.OwnerAccess;

/**
 * Whom one open hub acts for: its player, or a company the player works for. The choice is looked at
 * again every time it is used, so a player who was dismissed, whose company closed, or whose server
 * switched companies off, acts for themselves from that moment on.
 */
final class HubActor {
    private final ServerPlayer player;
    private UUID wanted;

    HubActor(ServerPlayer player, UUID wanted) {
        this.player = player;
        this.wanted = wanted == null ? player.getUUID() : wanted;
    }

    /** {@code wanted} when it is a company {@code player} works for and companies are on; the player otherwise. */
    static UUID valid(EconomyStore store, boolean companies, UUID wanted, UUID player) {
        if (wanted == null || wanted.equals(player) || !CompanyAccountId.isCompany(wanted)) return player;
        return companies && store.companies().may(wanted, player, CompanyPermission.VIEW) ? wanted : player;
    }

    private EconomyStore store() { return EconomyStore.get(player.level().getServer()); }

    /** The account the hub acts for right now. */
    UUID id() {
        wanted = valid(store(), CompanyWork.enabled(), wanted, player.getUUID());
        return wanted;
    }

    void actFor(UUID next) { wanted = next == null ? player.getUUID() : next; }

    /** The company the hub acts for; null when it acts for the player. */
    Company company() {
        UUID id = id();
        return CompanyAccountId.isCompany(id) ? store().companies().get(id) : null;
    }

    /** The player's role in the company the hub acts for; null when it acts for the player. */
    CompanyRole role() {
        Company company = company();
        return company == null ? null : company.role(player.getUUID());
    }

    boolean may(CompanyPermission what) {
        Company company = company();
        return company == null || company.may(player.getUUID(), what);
    }

    /** Whether the player may spend {@code credits} of the company's; says why not. Always true for the player's own. */
    boolean maySpend(long credits) {
        UUID id = id();
        CompanyResult result = OwnerAccess.maySpend(store(), id, player.getUUID(), credits, 0L,
                NeroEconomyCommon.CURRENCY_PROVIDER.now());
        if (!result.ok()) player.sendSystemMessage(Component.translatable(result.key()));
        return result.ok();
    }

    /** Counts what was spent against a manager's daily limit. */
    void spent(long credits) {
        Company company = company();
        if (company != null && credits > 0L) store().companies().spent(company, player.getUUID(), credits,
                NeroEconomyCommon.CURRENCY_PROVIDER.now());
    }

    /** {@code quantity * unit + extra}, held at the largest number there is. */
    static long cost(long quantity, long unit, long extra) {
        try {
            return Math.addExact(Math.multiplyExact(quantity, unit), extra);
        } catch (ArithmeticException tooMuch) {
            return Long.MAX_VALUE;
        }
    }
}
