package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static za.co.neroland.neroeconomy.company.CompanyWorld.DAY;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.book.OrderSource;
import za.co.neroland.neroeconomy.book.VaultGoods;
import za.co.neroland.neroeconomy.company.shares.ShareRules;
import za.co.neroland.neroeconomy.company.shares.ShareViews;
import za.co.neroland.neroeconomy.goods.Lot;

/** The way to a listing, and orders for shares: who may place them, how they meet and what they move. */
class ShareMarketTest {
    private final ListedWorld world = new ListedWorld();
    private final UUID ada = world.ada;
    private final UUID ben = world.ben;
    private final UUID cleo = world.cleo;
    private final UUID dora = world.dora;
    private final UUID elsa = world.elsa;
    private final UUID id = world.id;

    @AfterEach void done() { world.done(); }

    private void sold(int buyer, long amount) {
        world.market().sold(world.company().account(), CompanyWorld.account(new UUID(7L, buyer)), amount);
    }

    private ShareViews.Bar bar() { return world.market().bar(id, world.now); }

    // --- the bar -----------------------------------------------------------------------------

    @Test void onlySalesToPlayersFromOutsideCount() {
        world.rules(ShareRules.defaults());
        sold(1, 500L);
        sold(2, 500L);
        world.market().sold(world.company().account(), world.company().account(), 500L);
        world.market().sold(CompanyWorld.account(cleo), CompanyWorld.account(dora), 500L);
        assertEquals(0L, bar().sales());
        sold(3, 500L);
        sold(3, 500L);
        assertEquals(1_000L, bar().sales());
        assertEquals(1, bar().customers());
        assertFalse(bar().met());
    }

    /** Meals, fares and tickets sold by other mods are sales like any other. */
    @Test void whatOtherModsPayACompanyCounts() {
        world.rules(ShareRules.defaults());
        var credits = za.co.neroland.neroeconomy.NeroEconomyCommon.CREDITS;
        assertTrue(world.store.ledger().transfer(cleo, id, credits, 300L));
        assertTrue(world.store.ledger().transfer(ben, id, credits, 300L), "staff may pay, but are no customers");
        assertEquals(300L, bar().sales());
        assertEquals(1, bar().customers());
    }

    @Test void theIdsOfCustomersGoOnceEnoughAreCounted() {
        world.rules(ShareRules.defaults());
        for (int buyer = 3; buyer < 7; buyer++) sold(buyer, 2_500L);
        assertEquals(4, bar().customers());
        assertTrue(world.saved().contains(cleo.toString()));
        sold(7, 1L);
        assertEquals(5, bar().customers());
        for (int buyer = 3; buyer < 8; buyer++) assertFalse(world.saved().contains(new UUID(7L, buyer).toString()));
        sold(8, 1L);
        assertEquals(5, bar().customers());
        assertEquals(10_002L, bar().sales());
        world.reload();
        assertEquals(5, bar().customers());
        assertEquals(10_002L, bar().sales());
    }

    @Test void whoJoinsTheStaffIsNoCustomerAnyMore() {
        world.rules(ShareRules.defaults());
        sold(3, 100L);
        world.hire(id, cleo, CompanyRole.WORKER);
        assertEquals(0, bar().customers());
        assertFalse(world.saved().contains(cleo.toString()));
        assertEquals(100L, bar().sales());
    }

    @Test void aCompanyListsOnlyWhenTheWholeBarIsMet() {
        world.rules(ShareRules.defaults());
        for (int buyer = 3; buyer < 8; buyer++) sold(buyer, 2_000L);
        world.refused(CompanyResult.NOT_READY_TO_LIST, world.market().list(id, ada, 10, 100L, world.now));
        world.later(14L * DAY - 1L);
        world.refused(CompanyResult.NOT_READY_TO_LIST, world.market().list(id, ada, 10, 100L, world.now));
        world.later(1L);
        assertTrue(bar().met());
        world.ok(world.market().list(id, ada, 10, 100L, world.now));
        assertTrue(world.market().isListed(id));
    }

    @Test void aSaleOnTheOrderBookCounts() {
        world.rules(ShareRules.defaults());
        AccountId account = world.company().account();
        world.stockCompany(id, new Lot(CompanyWorld.DIAMOND, 10, Lot.PRISTINE));
        assertTrue(world.store.book().placeSell(world.env, account, new Lot(CompanyWorld.DIAMOND, 10, Lot.PRISTINE), 100L,
                OrderSource.VAULT, VaultGoods.origin(world.store, world.env, account), null).ok());
        AccountId buyer = CompanyWorld.account(cleo);
        assertTrue(world.store.book().placeBuy(world.env, buyer, CompanyWorld.DIAMOND, 10, 100L, OrderSource.VAULT, false,
                VaultGoods.receiver(world.store, world.env, buyer), null).ok());
        assertEquals(1_000L, bar().sales());
        assertEquals(1, bar().customers());
    }

    // --- listing -----------------------------------------------------------------------------

    @Test void onlyTheOwnerListsAndOnlyOnce() {
        world.refused(CompanyResult.NOT_ALLOWED, world.market().list(id, ben, 10, 100L, world.now));
        world.refused(CompanyResult.TOO_LITTLE, world.market().list(id, ada, 0, 100L, world.now));
        world.refused(CompanyResult.TOO_LITTLE, world.market().list(id, ada, 10, 0L, world.now));
        world.refused(CompanyResult.TOO_MUCH, world.market().list(id, ada, 1_001, 100L, world.now));
        assertNull(world.facts());
        assertEquals(List.of(), world.market().listed());
        world.list(200);
        world.refused(CompanyResult.ALREADY_LISTED, world.market().list(id, ada, 10, 100L, world.now));
        assertEquals(List.of(id), world.market().listed());
        assertEquals(new ShareViews.Facts(world.now, 100L, 100L, 80L, 120L, 10L, 1_000, 200L, 0L, 200L, 10L), world.facts());
        assertEquals(CompanyResult.FOUNDING_OVER,
                world.companies().invite(id, ada, cleo, CompanyRole.WORKER, true, CompanyWorld.RULES, world.now));
    }

    @Test void newSharesBringTheirPriceIntoTheCompany() {
        world.list(200);
        world.buy(cleo, 10, 100L);
        assertEquals(10, world.shares(cleo));
        assertEquals(1_010, world.company().totalShares());
        assertEquals(99_000L, world.balance(cleo));
        assertEquals(11_000L, world.funds(id));
        // Capital, not income: nobody gets it back as profit.
        assertEquals(0L, world.company().total().income());
        assertEquals(190L, world.facts().newShares());
        assertEquals(List.of(new ShareViews.Level(100L, 190L)), world.market().levels(id, false, 5, world.now));
    }

    // --- matching ----------------------------------------------------------------------------

    @Test void theBestPriceGoesFirstThenTheOlderOrderAtThePriceOfTheOneThatWaited() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.buy(dora, 30, 100L);
        world.ok(world.cancelFirst(id, ada));
        world.sell(cleo, 5, 105L);
        world.sell(dora, 5, 105L);
        world.sell(dora, 5, 103L);
        long before = world.balance(elsa);
        world.buy(elsa, 12, 110L);
        // 5 at 103 from Dora, 5 at 105 from Cleo, who was there before Dora's second one, and 2 of that.
        assertEquals(5L * 103L + 7L * 105L, before - world.balance(elsa));
        assertEquals(12, world.shares(elsa));
        assertEquals(25, world.shares(cleo));
        assertEquals(23, world.shares(dora));
        assertEquals(0L, world.escrow());
        assertEquals(1, world.own(dora).orders().size());
        assertEquals(3, world.own(dora).orders().get(0).shares());

        // The other way round: a buy order waits, and the seller gets its price.
        world.ok(world.cancelFirst(dora, dora));
        world.buy(elsa, 4, 108L);
        assertEquals(432L, world.escrow());
        before = world.balance(dora);
        world.sell(dora, 3, 100L);
        assertEquals(324L, world.balance(dora) - before);
        assertEquals(108L, world.escrow());
        assertEquals(List.of(new ShareViews.Level(108L, 1L)), world.market().levels(id, true, 5, world.now));
    }

    @Test void nobodyTradesWithThemselves() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.ok(world.cancelFirst(id, ada));
        world.sell(cleo, 10, 90L);
        world.buy(cleo, 10, 110L);
        assertEquals(2, world.own(cleo).orders().size());
        // Somebody else's order goes past the one in the way.
        world.buy(dora, 10, 95L);
        assertEquals(10, world.shares(dora));
        assertEquals(20, world.shares(cleo));
    }

    @Test void offeredSharesStayWithTheirHolderButCannotBeOfferedTwice() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.sell(cleo, 20, 120L);
        assertEquals(30, world.own(cleo).held());
        assertEquals(10, world.own(cleo).free());
        world.refused(CompanyResult.NOT_ENOUGH_SHARES, world.market().placeSell(id, cleo, 11, 120L, world.now));
        world.refused(CompanyResult.NOT_ENOUGH_SHARES, world.market().placeSell(id, dora, 1, 120L, world.now));
    }

    @Test void ordersAreCountedAndOnlyTheirOwnerEndsThem() {
        world.listEmpty();
        for (int i = 0; i < 5; i++) world.buy(cleo, 1, 90L + i);
        world.refused(CompanyResult.TOO_MANY_ORDERS, world.market().placeBuy(id, cleo, 1, 90L, world.now));
        assertEquals(460L, world.escrow());
        long order = world.own(cleo).orders().get(0).id();
        world.refused(CompanyResult.NOT_ALLOWED, world.market().cancel(id, dora, order, world.now));
        world.refused(CompanyResult.NOT_ALLOWED, world.market().cancel(id, ada, order, world.now));
        world.ok(world.market().cancel(id, cleo, order, world.now));
        world.refused(CompanyResult.NO_ORDER, world.market().cancel(id, cleo, order, world.now));
        assertEquals(370L, world.escrow());
        world.buy(cleo, 1, 90L);
    }

    @Test void startingCreditsAndCompaniesBuyNoShares() {
        world.list(200);
        UUID fresh = world.newcomer(9);
        world.refused(CompanyResult.NO_CREDITS, world.market().placeBuy(id, fresh, 1, 100L, world.now));
        UUID other = world.found(cleo, "Gold Works", 5_000L);
        world.refused(CompanyResult.NOT_ALLOWED, world.market().placeBuy(id, other, 1, 100L, world.now));
        world.refused(CompanyResult.NOT_LISTED, world.market().placeBuy(other, dora, 1, 100L, world.now));
    }

    // --- limits ------------------------------------------------------------------------------

    @Test void aNewOrderHasToBeWithinTodaysLimits() {
        world.list(200);
        world.refused(CompanyResult.OUTSIDE_LIMITS, world.market().placeBuy(id, cleo, 1, 121L, world.now));
        world.refused(CompanyResult.OUTSIDE_LIMITS, world.market().placeBuy(id, cleo, 1, 79L, world.now));
        world.buy(cleo, 1, 120L);
        assertEquals(99_900L, world.balance(cleo));
    }

    @Test void aLowPriceCanStillMoveByOneCredit() {
        world.ok(world.market().list(id, ada, 200, 2L, world.now));
        assertEquals(1L, world.facts().low());
        assertEquals(3L, world.facts().high());
    }

    @Test void theLimitsFollowTheLastPriceOfTheDayBeforeAndOrdersOutsideWait() {
        world.list(200);
        world.buy(cleo, 40, 100L);
        world.ok(world.cancelFirst(id, ada));
        world.sell(cleo, 10, 120L);
        world.buy(dora, 10, 120L);
        assertEquals(120L, world.facts().last());
        assertEquals(100L, world.facts().reference());
        world.sell(cleo, 5, 120L);
        world.buy(elsa, 5, 82L);
        world.days(1);
        assertEquals(120L, world.facts().reference());
        assertEquals(96L, world.facts().low());
        assertEquals(144L, world.facts().high());
        assertTrue(world.own(elsa).orders().get(0).waiting());
        assertEquals(0L, world.facts().wanted());
        assertEquals(List.of(), world.market().levels(id, true, 5, world.now));
        // A lower offer does not reach the order that waits outside the limits.
        world.sell(cleo, 1, 96L);
        assertEquals(0, world.shares(elsa));
        world.buy(dora, 1, 96L);
        world.days(1);
        assertEquals(96L, world.facts().reference());
        assertFalse(world.own(elsa).orders().get(0).waiting());
        // What a new day brings together meets by itself.
        world.sell(cleo, 5, 80L);
        assertEquals(5, world.shares(elsa));
    }

    @Test void twoPlayersCannotTradeThePriceUpBetweenThem() {
        world.list(200);
        world.buy(cleo, 60, 100L);
        world.ok(world.cancelFirst(id, ada));
        world.sell(cleo, 20, 110L);
        world.buy(dora, 20, 110L);
        assertEquals(110L, world.facts().last());
        world.sell(cleo, 5, 120L);
        world.buy(dora, 5, 120L);
        assertEquals(110L, world.facts().last());
        // Nor by trading them back.
        world.sell(dora, 5, 119L);
        world.buy(cleo, 5, 119L);
        assertEquals(110L, world.facts().last());
        world.sell(cleo, 1, 115L);
        world.buy(elsa, 1, 115L);
        assertEquals(115L, world.facts().last());
        world.days(1);
        world.sell(cleo, 1, 120L);
        world.buy(dora, 1, 120L);
        assertEquals(120L, world.facts().last());
    }

    @Test void foundersHoldTheirSharesForAWeek() {
        world.listEmpty();
        assertTrue(world.own(ben).founder());
        assertEquals(world.now + 7L * DAY, world.own(ben).lockedUntil());
        world.refused(CompanyResult.FOUNDER_LOCK, world.market().placeSell(id, ben, 10, 100L, world.now));
        world.days(6);
        world.refused(CompanyResult.FOUNDER_LOCK, world.market().placeSell(id, ben, 10, 100L, world.now));
        world.days(1);
        assertEquals(0L, world.own(ben).lockedUntil());
        world.sell(ben, 10, 100L);
        world.buy(cleo, 10, 100L);
        assertEquals(390, world.shares(ben));
        assertEquals(1_000, world.company().totalShares());
        assertEquals(97_000L, world.balance(ben));
    }

    @Test void nobodyButAFounderGetsPastAQuarter() {
        world.ok(world.market().list(id, ada, 1_000, 10L, world.now));
        assertEquals(250, world.own(cleo).mostToBuy());
        world.refused(CompanyResult.SHARE_LIMIT, world.market().placeBuy(id, cleo, 251, 10L, world.now));
        world.buy(cleo, 100, 8L);
        assertEquals(150, world.own(cleo).mostToBuy());
        world.refused(CompanyResult.SHARE_LIMIT, world.market().placeBuy(id, cleo, 151, 10L, world.now));
        world.buy(cleo, 150, 10L);
        // 150 held and 100 ordered of 1,150: a quarter is 287.
        assertEquals(37, world.own(cleo).mostToBuy());
        world.buy(ben, 600, 10L);
        assertEquals(1_000, world.shares(ben));
    }

    // --- the company's own orders ------------------------------------------------------------

    @Test void boughtBackSharesCeaseToExist() {
        world.payIn(90_000L);
        world.list(200);
        world.buy(cleo, 50, 100L);
        world.refused(CompanyResult.COMPANY_ORDER_OPEN, world.market().buyBack(id, ada, 10, 100L, world.now));
        world.ok(world.cancelFirst(id, ada));
        world.refused(CompanyResult.NOT_ALLOWED, world.market().buyBack(id, ben, 10, 100L, world.now));
        long funds = world.funds(id);
        long costs = world.company().total().costs();
        world.ok(world.market().buyBack(id, ada, 10, 100L, world.now));
        assertEquals(funds - 1_000L, world.funds(id));
        world.sell(cleo, 20, 100L);
        assertEquals(40, world.shares(cleo));
        assertEquals(1_040, world.company().totalShares());
        assertEquals(10, world.own(cleo).orders().get(0).shares());
        // Neither a cost nor income.
        assertEquals(costs, world.company().total().costs());
        assertEquals(0L, world.company().total().income());
    }

    @Test void aBuyBackCostsNoMoreThanAShareIsWorth() {
        world.listEmpty();
        // 10,000 credits over 1,000 shares, while shares trade at 100.
        assertEquals(10L, world.facts().worth());
        assertEquals(0L, world.facts().highestBuyBack());
        world.refused(CompanyResult.OVER_WORTH, world.market().buyBack(id, ada, 1, 100L, world.now));
        world.payIn(89_001L);
        // 99 and a bit: rounded up.
        assertEquals(99L, world.facts().worth());
        assertEquals(100L, world.facts().highestBuyBack());
        world.refused(CompanyResult.OVER_WORTH, world.market().buyBack(id, ada, 1, 101L, world.now));
        world.ok(world.market().buyBack(id, ada, 5, 100L, world.now));
        // What the order itself holds still belongs to the company.
        assertEquals(100L, world.facts().highestBuyBack());
    }

    @Test void aBuyBackWaitsWhileItPaysMoreThanAShareIsWorth() {
        world.payIn(90_000L);
        world.list(100);
        world.buy(cleo, 100, 100L);
        world.ok(world.market().buyBack(id, ada, 5, 100L, world.now));
        world.ok(world.companies().shareProfit(id, ada, 10_000L, CompanyWorld.RULES));
        world.sell(cleo, 5, 100L);
        assertEquals(100, world.shares(cleo));
        assertEquals(0L, world.facts().wanted());
        assertTrue(world.own(id).orders().get(0).waiting());
        world.ok(world.companies().payIn(id, ben, 9_000L, CompanyWorld.RULES));
        world.step();
        assertEquals(95, world.shares(cleo));
        assertEquals(1_095, world.company().totalShares());
    }

    @Test void aBuyBackNeverMovesThePrice() {
        world.payIn(90_000L);
        world.list(100);
        world.buy(cleo, 50, 100L);
        world.buy(dora, 50, 100L);
        world.days(1);
        world.ok(world.market().buyBack(id, ada, 60, 90L, world.now));
        world.sell(cleo, 30, 90L);
        world.sell(dora, 30, 90L);
        assertEquals(1_040, world.company().totalShares());
        assertEquals(100L, world.facts().last());
        world.days(1);
        assertEquals(80L, world.facts().low());
    }

    @Test void onlyTheCompanyThatChangedIsCountedOn() {
        world.listEmpty();
        UUID other = world.found(cleo, "Gold Works", 5_000L);
        world.ok(world.market().list(other, cleo, 10, 10L, world.now));
        long mine = world.market().revision(id);
        long theirs = world.market().revision(other);
        long company = world.companies().revision(id);
        world.ok(world.market().placeBuy(other, dora, 5, 10L, world.now));
        assertEquals(mine, world.market().revision(id));
        assertTrue(world.market().revision(other) > theirs);
        assertEquals(company, world.companies().revision(id));
        assertEquals(-1L, world.market().revision(cleo));
    }

    @Test void wagesOwedCannotBuySharesBack() {
        world.ok(world.market().list(id, ada, 1, 1L, world.now));
        world.ok(world.cancelFirst(id, ada));
        world.hire(id, dora, CompanyRole.WORKER);
        world.ok(world.companies().setWage(id, ada, dora, 1_000L, CompanyWorld.RULES));
        world.ok(world.companies().shareProfit(id, ada, 9_500L, CompanyWorld.RULES));
        world.workHalfHour(dora);
        assertEquals(0L, world.companies().free(world.company()));
        world.refused(CompanyResult.NO_CREDITS, world.market().buyBack(id, ada, 1, 1L, world.now));
    }

    @Test void oneShareAlwaysRemains() {
        world.ok(world.market().list(id, ada, 1, 1L, world.now));
        world.ok(world.cancelFirst(id, ada));
        world.refused(CompanyResult.TOO_MUCH, world.market().buyBack(id, ada, 1_000, 1L, world.now));
        world.ok(world.market().buyBack(id, ada, 999, 1L, world.now));
        world.days(7);
    }

    // --- time, switches and saving -----------------------------------------------------------

    @Test void anOrderEndsAfterAWeekAndPaysBack() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.buy(dora, 10, 90L);
        long before = world.balance(dora);
        world.days(6);
        assertEquals(900L, world.escrow());
        world.days(1);
        assertEquals(before + 900L, world.balance(dora));
        assertEquals(0L, world.facts().newShares());
        assertEquals(List.of(), world.own(dora).orders());
    }

    @Test void whileListingIsOffNothingHappensButCancelling() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.buy(dora, 10, 90L);
        world.rules(ListedWorld.CLOSED);
        assertTrue(world.market().paused());
        world.refused(CompanyResult.TRADING_OFF, world.market().placeBuy(id, elsa, 1, 100L, world.now));
        world.refused(CompanyResult.TRADING_OFF, world.market().placeSell(id, cleo, 1, 100L, world.now));
        world.refused(CompanyResult.TRADING_OFF, world.market().buyBack(id, ada, 1, 100L, world.now));
        UUID other = world.found(cleo, "Gold Works", 5_000L);
        world.refused(CompanyResult.TRADING_OFF, world.market().list(other, cleo, 1, 100L, world.now));
        world.days(20);
        assertEquals(900L, world.escrow());
        world.ok(world.cancelFirst(dora, dora));
        assertEquals(0L, world.escrow());
        // Somebody who holds shares still gets their part of the profit.
        long before = world.balance(cleo);
        world.ok(world.companies().shareProfit(id, ada, 1_030L, CompanyWorld.RULES));
        assertEquals(30L, world.balance(cleo) - before);
    }

    @Test void aMarketAnOperatorClosedTradesNoSharesEither() {
        world.list(200);
        world.buy(cleo, 30, 90L);
        world.store.admin().setMarketFrozen(true);
        assertTrue(world.market().paused());
        world.refused(CompanyResult.MARKET_CLOSED, world.market().placeBuy(id, dora, 1, 100L, world.now));
        world.ok(world.cancelFirst(cleo, cleo));
        world.store.admin().setMarketFrozen(false);
        world.buy(dora, 1, 100L);
    }

    @Test void everythingSurvivesASave() {
        world.list(200);
        world.buy(cleo, 30, 100L);
        world.buy(dora, 10, 90L);
        world.sell(cleo, 5, 115L);
        ShareViews.Facts facts = world.facts();
        ShareViews.Own own = world.own(dora);
        String saved = world.saved();
        world.reload();
        assertEquals(saved, world.saved());
        assertEquals(facts, world.facts());
        assertEquals(own, world.own(dora));
        world.sound();
        world.sell(cleo, 10, 90L);
        assertEquals(10, world.shares(dora));
        long newest = world.own(cleo).orders().get(0).id();
        world.sell(cleo, 1, 116L);
        assertTrue(world.own(cleo).orders().get(1).id() > newest);
    }
}
