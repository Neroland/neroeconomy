package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import com.mojang.serialization.JsonOps;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.company.shares.ShareRules;
import za.co.neroland.neroeconomy.company.shares.ShareViews;

/** A {@link CompanyWorld} with one company of two founders, ready to go on the market, and players to trade with. */
final class ListedWorld extends CompanyWorld {
    /** Listing without the bar, so that a test starts on the market; everything else as it ships. */
    static final ShareRules OPEN = new ShareRules(true, 0, 0L, 0, 20, 1_000L);
    static final ShareRules CLOSED = new ShareRules(false, 0, 0L, 0, 20, 1_000L);

    final UUID ada = player(1, 100_000L);
    final UUID ben = player(2, 100_000L);
    final UUID cleo = player(3, 100_000L);
    final UUID dora = player(4, 100_000L);
    final UUID elsa = player(5, 100_000L);
    /** Ada owns it with 600 of its 1,000 shares, Ben is a manager with 400. */
    final UUID id;
    private ShareRules rules = OPEN;

    ListedWorld() {
        id = found(ada, "Iron Works", 6_000L);
        coFound(id, ben, 4_000L);
        rules(OPEN);
    }

    void rules(ShareRules set) {
        rules = set;
        market().setRules(() -> rules);
    }

    ShareMarket market() { return store.shareMarket(); }
    Company company() { return get(id); }
    int shares(UUID holder) { return company().shares(holder); }
    ShareViews.Facts facts() { return market().facts(id, now); }
    ShareViews.Own own(UUID holder) { return market().own(id, holder, now); }

    /** Puts the company on the market with this many new shares at 100 credits. */
    void list(int shares) { ok(market().list(id, ada, shares, 100L, now)); }

    /** On the market, with the new shares taken off it again. */
    void listEmpty() {
        list(1);
        ok(cancelFirst(id, ada));
    }

    /** Ada puts credits into the company, which makes every share worth more. */
    void payIn(long credits) { ok(companies().payIn(id, ada, credits, RULES)); }

    void buy(UUID who, int shares, long price) { ok(market().placeBuy(id, who, shares, price, now)); }
    void sell(UUID who, int shares, long price) { ok(market().placeSell(id, who, shares, price, now)); }

    CompanyResult cancelFirst(UUID account, UUID by) {
        return market().cancel(id, by, own(account).orders().get(0).id(), now);
    }

    void ok(CompanyResult result) {
        assertEquals(CompanyResult.OK, result);
        sound();
    }

    void refused(CompanyResult why, CompanyResult result) {
        assertEquals(why, result);
        sound();
    }

    /** No credit is made or lost, and escrow holds exactly what the open orders have in it. */
    void sound() {
        assertTrue(invariants());
        assertEquals(store.escrowObligations(), escrow());
    }

    /** Lets time go by; the ledger's clock and the one company calls are given stay together. */
    void later(long millis) {
        now += millis;
        wall = now;
    }

    /** What the server does once a minute. */
    void step() {
        companies().housekeeping(RULES, now, windUp());
        sound();
    }

    /** A few days, each with its steps and with Ada online, so that nobody counts as gone. */
    void days(int count) {
        for (int i = 0; i < count; i++) {
            later(DAY);
            companies().online(java.util.List.of(ada), 1, RULES, now);
            step();
        }
    }

    String saved() { return ShareMarket.CODEC.encodeStart(JsonOps.INSTANCE, market()).getOrThrow().toString(); }

    @Override public void reload() {
        super.reload();
        market().setRules(() -> rules);
    }
}
