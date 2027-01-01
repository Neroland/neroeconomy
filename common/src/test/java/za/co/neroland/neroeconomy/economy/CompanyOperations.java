package za.co.neroland.neroeconomy.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;

import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.book.OrderSource;
import za.co.neroland.neroeconomy.book.VaultGoods;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.company.shares.ShareRules;
import za.co.neroland.neroeconomy.company.shares.ShareViews;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.rules.RuleSide;
import za.co.neroland.neroeconomy.rules.RulesSection;

/**
 * The fuzzer's company operations, run by {@code CompanyFuzzTest} on top of the standard ones:
 * players found companies, hire, pay in, trade and close while everything else goes on around them.
 */
final class CompanyOperations {
    private CompanyOperations() { }

    /** Cheap to found, so that there are always some; two owned, so closing and founding mix. */
    static final CompanyRules RULES = new CompanyRules(true, 5L, 20L, 2, 4, 6, 50L, List.of());
    /** A bar that is soon met, so that many companies get onto the market and trade there. */
    static final ShareRules SHARES = new ShareRules(true, 0, 30L, 1, 20, 50L);

    static List<FuzzOperation> all() {
        return List.of(
                op("company_found", 60, CompanyOperations::found),
                op("company_hire", 60, CompanyOperations::hire),
                op("company_wage", 40, CompanyOperations::wage),
                op("company_online", 60, CompanyOperations::online),
                op("company_pay_in", 40, CompanyOperations::payIn),
                op("company_share_profit", 30, CompanyOperations::shareProfit),
                op("company_sell", 60, CompanyOperations::sell),
                op("company_buy", 60, CompanyOperations::buy),
                op("company_rule", 30, CompanyOperations::rule),
                op("company_leave", 10, CompanyOperations::leave),
                op("company_vote", 20, CompanyOperations::vote),
                op("company_housekeeping", 20, CompanyOperations::housekeeping),
                op("company_close", 4, CompanyOperations::close),
                op("share_list", 30, CompanyOperations::list),
                op("share_buy", 120, CompanyOperations::buyShares),
                op("share_sell", 120, CompanyOperations::sellShares),
                op("share_buy_back", 30, CompanyOperations::buyBack),
                op("share_cancel", 20, CompanyOperations::cancelShares),
                op("share_issue_vote", 20, CompanyOperations::issueVote),
                op("share_close_vote", 3, CompanyOperations::closeVote));
    }

    private static FuzzOperation op(String name, int weight, ToLongFunction<FuzzWorld> run) {
        return new FuzzOperation() {
            @Override public String name() { return name; }
            @Override public int weight() { return weight; }
            @Override public long run(FuzzWorld world) { return run.applyAsLong(world); }
        };
    }

    private static long flag(CompanyResult result) { return result == CompanyResult.OK ? 1L : 0L; }

    private static CompanySection companies(FuzzWorld world) { return world.store.companies(); }

    private static Company any(FuzzWorld world) {
        List<Company> all = companies(world).all();
        return all.isEmpty() ? null : all.get(world.random.nextInt(all.size()));
    }

    private static UUID anyStaff(FuzzWorld world, Company company) {
        List<UUID> staff = company.staff();
        return staff.get(world.random.nextInt(staff.size()));
    }

    private static long found(FuzzWorld world) {
        return flag(companies(world).found(world.player(), "Company " + world.random.nextInt(60), CompanyLogo.DEFAULT,
                world.random.nextInt(world.random.nextInt(3) == 0 ? 5_000 : 400), RULES, new UUID(world.random.nextLong(), world.random.nextLong()),
                world.ledger().now()).result());
    }

    private static long hire(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        long now = world.ledger().now();
        UUID player = world.player();
        boolean founder = world.random.nextInt(3) == 0;
        CompanyRole role = world.random.nextBoolean() ? CompanyRole.WORKER : CompanyRole.MANAGER;
        companies(world).invite(company.id(), anyStaff(world, company), player, role, founder, RULES, now);
        long result = flag(companies(world).accept(company.id(), player, founder ? world.random.nextInt(300) : 0L, RULES, now));
        shares(company);
        return result;
    }

    /** All shares are held by somebody, but for those that went with an erased player. */
    private static void shares(Company company) {
        assertTrue(company.totalShares() >= 0 && company.totalShares() <= ShareRules.MOST_SHARES);
    }

    // --- the share market --------------------------------------------------------------------

    private static ShareMarket market(FuzzWorld world) { return world.store.shareMarket(); }

    private static Company anyListed(FuzzWorld world) {
        List<UUID> listed = market(world).listed();
        return listed.isEmpty() ? null : companies(world).get(listed.get(world.random.nextInt(listed.size())));
    }

    private static long list(FuzzWorld world) {
        Company company = any(world);
        return company == null ? 0L : flag(market(world).list(company.id(), company.owner(),
                1 + world.random.nextInt(300), 1 + world.random.nextInt(12), world.ledger().now()));
    }

    /** A price around today's limits, now and then outside them. */
    private static long sharePrice(FuzzWorld world, Company company) {
        ShareViews.Facts facts = market(world).facts(company.id(), world.ledger().now());
        return facts.low() + world.random.nextInt((int) Math.min(10_000L, facts.high() - facts.low()) + 2);
    }

    private static long buyShares(FuzzWorld world) {
        Company company = anyListed(world);
        if (company == null) return 0L;
        long result = flag(market(world).placeBuy(company.id(), world.player(), 1 + world.random.nextInt(40),
                sharePrice(world, company), world.ledger().now()));
        shares(company);
        return result;
    }

    private static long sellShares(FuzzWorld world) {
        Company company = anyListed(world);
        if (company == null) return 0L;
        // Most players hold none: look for one who does.
        UUID player = world.player();
        for (int i = 0; i < 4 && company.shares(player) == 0; i++) player = world.player();
        int total = company.totalShares();
        long now = world.ledger().now() + (world.random.nextInt(4) == 0 ? ShareRules.LOCK_DAYS * CompanyRules.DAY : 0L);
        long result = flag(market(world).placeSell(company.id(), player, 1 + world.random.nextInt(60),
                sharePrice(world, company), now));
        // Only the company itself makes or destroys shares.
        assertTrue(company.totalShares() <= total);
        return result;
    }

    private static long buyBack(FuzzWorld world) {
        Company company = anyListed(world);
        return company == null ? 0L : flag(market(world).buyBack(company.id(), company.owner(),
                1 + world.random.nextInt(20), sharePrice(world, company), world.ledger().now()));
    }

    private static long cancelShares(FuzzWorld world) {
        Company company = anyListed(world);
        if (company == null) return 0L;
        UUID player = world.random.nextInt(4) == 0 ? company.id() : world.player();
        List<ShareViews.OwnOrder> orders = market(world).own(company.id(), player, world.ledger().now()).orders();
        if (orders.isEmpty()) return 0L;
        return flag(market(world).cancel(company.id(), player.equals(company.id()) ? company.owner() : player,
                orders.get(world.random.nextInt(orders.size())).id(), world.ledger().now()));
    }

    private static long issueVote(FuzzWorld world) {
        Company company = anyListed(world);
        if (company == null) return 0L;
        long result = flag(companies(world).callIssueVote(company.id(), company.owner(), 1 + world.random.nextInt(100),
                sharePrice(world, company), RULES, world.ledger().now()));
        castVote(world, company, company.owner(), true);
        return result;
    }

    private static CompanyResult castVote(FuzzWorld world, Company company, UUID who, boolean yes) {
        CompanySection.VoteView vote = companies(world).vote(company, who);
        return companies(world).castVote(company.id(), who, vote == null ? 0L : vote.id(), yes);
    }

    private static long closeVote(FuzzWorld world) {
        Company company = anyListed(world);
        if (company == null) return 0L;
        long result = flag(companies(world).callCloseVote(company.id(), company.owner(), RULES, world.ledger().now()));
        castVote(world, company, company.owner(), true);
        return result;
    }

    private static long wage(FuzzWorld world) {
        Company company = any(world);
        return company == null ? 0L : flag(companies(world).setWage(company.id(), company.owner(),
                anyStaff(world, company), world.random.nextInt(60), RULES));
    }

    private static long online(FuzzWorld world) {
        long before = owed(world);
        long paidBefore = held(world);
        companies(world).online(world.players.subList(0, 1 + world.random.nextInt(FuzzWorld.PLAYERS)),
                600 + world.random.nextInt(1_300), RULES, world.ledger().now());
        for (Company company : companies(world).all()) assertTrue(company.owedTotal() >= 0L);
        return before == owed(world) && paidBefore == held(world) ? 0L : 1L;
    }

    private static long owed(FuzzWorld world) {
        long sum = 0L;
        for (Company company : companies(world).all()) sum += company.owedTotal();
        return sum;
    }

    private static long held(FuzzWorld world) {
        long sum = 0L;
        for (Company company : companies(world).all()) sum += companies(world).balance(company);
        return sum;
    }

    private static long payIn(FuzzWorld world) {
        Company company = any(world);
        return company == null ? 0L
                : flag(companies(world).payIn(company.id(), anyStaff(world, company), world.amount(), RULES));
    }

    private static long shareProfit(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        long result = flag(companies(world).shareProfit(company.id(), company.owner(), 1_000L + world.random.nextInt(2_000), RULES));
        if (result == 1L) assertTrue(companies(world).balance(company) >= company.owedTotal());
        return result;
    }

    private static long sell(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        CompanyAccountId account = company.account();
        List<Lot> held = world.vault().stacks(account);
        Lot lot = held.isEmpty() || world.random.nextInt(4) == 0 ? world.lot() : held.get(world.random.nextInt(held.size()));
        boolean hand = world.random.nextInt(3) == 0;
        return BookOperations.outcome(world.store.book().placeSell(world.env, account, lot, BookOperations.price(world),
                hand ? OrderSource.HAND : OrderSource.VAULT,
                hand ? BookOperations.hand(world) : VaultGoods.origin(world.store, world.env, account),
                BookOperations.id(world)));
    }

    private static long buy(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        CompanyAccountId account = company.account();
        return BookOperations.outcome(world.store.book().placeBuy(world.env, account,
                FuzzWorld.ITEMS[world.random.nextInt(FuzzWorld.ITEMS.length)], 1 + world.random.nextInt(10),
                BookOperations.price(world), OrderSource.VAULT, false,
                VaultGoods.receiver(world.store, world.env, account), BookOperations.id(world)));
    }

    private static long rule(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        RuleSide side = world.random.nextBoolean() ? RuleSide.BUY : RuleSide.SELL;
        return world.store.rules().add(world.env, company.account(), side, false,
                FuzzWorld.ITEMS[world.random.nextInt(FuzzWorld.ITEMS.length)], BookOperations.price(world),
                1 + world.random.nextInt(20), 1 + world.random.nextInt(60), RulesSection.VAULT,
                BookOperations.id(world)).ok() ? 1L : 0L;
    }

    private static long leave(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        UUID player = anyStaff(world, company);
        long result = flag(companies(world).remove(company.id(), player, player));
        shares(company);
        return result;
    }

    private static long vote(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        // Called as if a month had gone by: in a run the owner is online far too often for a real one.
        long away = world.ledger().now() + CompanyRules.VOTE_AFTER_DAYS * CompanyRules.DAY;
        companies(world).callVote(company.id(), anyStaff(world, company), anyStaff(world, company), RULES, away);
        return flag(castVote(world, company, anyStaff(world, company), world.random.nextBoolean()));
    }

    private static long housekeeping(FuzzWorld world) {
        int before = companies(world).all().size();
        // Now and then as if every owner had been away for months, which closes them all at once.
        // More often as if a few days had passed, so that votes and orders for shares run out.
        int skip = world.random.nextInt(40);
        long now = world.ledger().now() + (skip == 0 ? (CompanyRules.CLOSE_AFTER_DAYS + 1) * CompanyRules.DAY
                : skip < 6 ? (CompanyRules.VOTE_DAYS + world.random.nextInt(5)) * CompanyRules.DAY : 0L);
        ending(world, windUp -> companies(world).housekeeping(RULES, now, windUp));
        for (Company company : companies(world).all()) assertTrue(company.owner() != null);
        return before - companies(world).all().size();
    }

    private static long close(FuzzWorld world) {
        Company company = any(world);
        if (company == null) return 0L;
        long[] result = {0L};
        long destroyed = ending(world, windUp ->
                result[0] = flag(companies(world).close(company.id(), company.owner(), false, windUp)));
        // A company that is closed has an owner, and every one of its goods goes to them.
        assertEquals(0L, destroyed);
        if (result[0] == 1L) {
            assertEquals(0L, world.ledger().getBalance(company.account(), za.co.neroland.neroeconomy.NeroEconomyCommon.CREDITS));
            assertEquals(0, world.vault().stackCount(company.account()));
            assertTrue(world.store.rules().rulesOf(company.account()).isEmpty());
            assertEquals(0, world.store.book().sellCount(company.account()));
            assertEquals(0, world.store.book().buyCount(company.account()));
        }
        return result[0];
    }

    /** The company part of a player's erasure, which runs before every other part. */
    static long erased(FuzzWorld world, UUID player) {
        if (companies(world).all().isEmpty()) return 0L;
        return ending(world, windUp -> companies(world).forgetPlayer(player, windUp, world.ledger().now()));
    }

    /** Runs something that may end companies and books the goods that ceased to exist for want of an heir. */
    private static long ending(FuzzWorld world, java.util.function.Consumer<CompanySection.WindUp> action) {
        Map<Lot.Key, Long> before = goods(world);
        action.accept(CompanyWork.windUp(world.store, world.env));
        Map<Lot.Key, Long> after = goods(world);
        long destroyed = 0L;
        for (Map.Entry<Lot.Key, Long> kind : before.entrySet()) {
            long gone = kind.getValue() - after.getOrDefault(kind.getKey(), 0L);
            assertTrue(gone >= 0L, "goods made from nothing");
            if (gone > 0L) world.destroyedInStore(kind.getKey(), gone);
            destroyed += gone;
        }
        return destroyed;
    }

    private static Map<Lot.Key, Long> goods(FuzzWorld world) {
        Map<Lot.Key, Long> held = new LinkedHashMap<>();
        world.store.forEachLot(lot -> held.merge(lot.key(), (long) lot.count(), Long::sum));
        return held;
    }
}
