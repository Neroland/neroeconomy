package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.trade.TradeWorld;

/** A {@link TradeWorld} with the calls every company test makes. */
class CompanyWorld extends TradeWorld {
    static final long DAY = CompanyRules.DAY;
    static final CompanyRules RULES = CompanyRules.defaults();
    static final CompanyRules OFF = new CompanyRules(false, RULES.foundingFee(), RULES.minCapital(), RULES.mostOwned(),
            RULES.mostWorked(), RULES.mostStaff(), RULES.wageCap(), List.of());

    /** The time company calls are given; the tests move it by whole days. */
    long now = 1_800_000_000_000L;

    CompanySection companies() { return store.companies(); }

    Company get(UUID id) { return companies().get(id); }

    UUID found(UUID owner, String name, long capital) {
        CompanySection.Founded founded = companies().found(owner, name, CompanyLogo.DEFAULT, capital, RULES,
                new UUID(name.hashCode(), 77L), now);
        assertEquals(CompanyResult.OK, founded.result());
        return founded.company().id();
    }

    /** Invites and accepts in one go. */
    void hire(UUID company, UUID player, CompanyRole role) {
        assertEquals(CompanyResult.OK, companies().invite(company, get(company).owner(), player, role, false, RULES, now));
        assertEquals(CompanyResult.OK, companies().accept(company, player, 0L, RULES, now));
        assertEquals(role, get(company).role(player));
    }

    void coFound(UUID company, UUID player, long capital) {
        assertEquals(CompanyResult.OK,
                companies().invite(company, get(company).owner(), player, CompanyRole.MANAGER, true, RULES, now));
        assertEquals(CompanyResult.OK, companies().accept(company, player, capital, RULES, now));
    }

    /** Votes in the vote that is running now. */
    CompanyResult castVote(UUID company, UUID player, boolean yes) {
        CompanySection.VoteView vote = get(company) == null ? null : companies().vote(get(company), player);
        return companies().castVote(company, player, vote == null ? 0L : vote.id(), yes);
    }

    long funds(UUID company) { return companies().balance(get(company)); }

    /** Half an hour online: a day's wage is earned. */
    void workHalfHour(UUID... players) { companies().online(List.of(players), 1_800, RULES, now); }

    CompanySection.WindUp windUp() { return CompanyWork.windUp(store, env); }

    void stockCompany(UUID company, Lot lot) {
        store.vault().deliver(get(company).account(), List.of(lot), env.settings().vaultCap(),
                env.settings().vaultHardBound(), env.limit());
    }

    void done() {
        assertTrue(invariants());
        close();
    }
}
