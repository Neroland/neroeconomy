package za.co.neroland.neroeconomy.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.shares.ShareRules;
import za.co.neroland.neroeconomy.company.shares.ShareViews;
import za.co.neroland.neroeconomy.hub.HubPages.RowRef;
import za.co.neroland.neroeconomy.hub.HubRouter.Result;

/** Companies on the stock market in the hub: what each intent does, and how the pages are laid out in rows. */
class SharePagesTest {
    private static final UUID COMPANY = new UUID(4L, 1L);
    private static final UUID ORDER = new UUID(4L, 2L);
    private static final UUID STAFF = new UUID(4L, 3L);
    private static final Map<UUID, RowRef> ROWS = Map.of(
            COMPANY, new RowRef(RowRef.Kind.SHARE_COMPANY, COMPANY, COMPANY.toString(), 0),
            ORDER, new RowRef(RowRef.Kind.SHARE_ORDER, null, "17", 0),
            STAFF, new RowRef(RowRef.Kind.COMPANY_STAFF, STAFF, "", 0));

    private final HubRouterTest.Recorder calls = new HubRouterTest.Recorder();

    private Result send(HubAction action, boolean frozen, UUID row, long a, long b) {
        calls.calls.clear();
        return HubRouter.route(new HubRouter.Intent(UUID.randomUUID(), action.tab(), action, row, a, b, ""),
                new HubRouter.Context(action.tab(), ROWS, frozen, true, false, false, null), calls);
    }

    private void does(String call, HubAction action, UUID row, long a, long b) {
        assertEquals(Result.OK, send(action, false, row, a, b), action.name());
        assertEquals(List.of(call), calls.calls);
    }

    @Test void eachIntentReachesItsOwnCall() {
        does("companyList 500 120", HubAction.COMPANY_LIST, null, 500, 120);
        does("companyIssueVote 50 130", HubAction.COMPANY_ISSUE_VOTE, null, 50, 130);
        does("companyBuyBack 10 90", HubAction.COMPANY_BUY_BACK, null, 10, 90);
        does("companyOrderCancel 17", HubAction.COMPANY_ORDER_CANCEL, ORDER, 0, 0);
        does("investSharePick SHARE_COMPANY", HubAction.INVEST_SHARE_PICK, COMPANY, 0, 0);
        does("investShareBuy 5 100", HubAction.INVEST_SHARE_BUY, null, 5, 100);
        does("investShareSell 5 100", HubAction.INVEST_SHARE_SELL, null, 5, 100);
        does("investShareCancel 17", HubAction.INVEST_SHARE_CANCEL, ORDER, 0, 0);
        does("investShareVote 17 true", HubAction.INVEST_SHARE_VOTE, null, 1, 17);
        does("investShareVote 17 false", HubAction.INVEST_SHARE_VOTE, null, 0, 17);
        does("companyVote 17 true", HubAction.COMPANY_VOTE, null, 1, 17);
    }

    @Test void nonsenseAndOtherRowsNeverGetThrough() {
        for (HubAction action : List.of(HubAction.COMPANY_LIST, HubAction.COMPANY_ISSUE_VOTE, HubAction.COMPANY_BUY_BACK,
                HubAction.INVEST_SHARE_BUY, HubAction.INVEST_SHARE_SELL)) {
            for (long[] bad : List.of(new long[] { 0, 10 }, new long[] { -1, 10 }, new long[] { 10, 0 },
                    new long[] { 10, -1 }, new long[] { ShareRules.MOST_SHARES + 1L, 10 },
                    new long[] { 10, ShareRules.MOST_PRICE + 1L }, new long[] { Long.MAX_VALUE, Long.MAX_VALUE })) {
                assertEquals(Result.BAD_NUMBER, send(action, false, null, bad[0], bad[1]), action.name());
                assertTrue(calls.calls.isEmpty());
            }
        }
        assertEquals(Result.BAD_NUMBER, send(HubAction.INVEST_SHARE_VOTE, false, null, 2, 17));
        assertEquals(Result.BAD_NUMBER, send(HubAction.COMPANY_VOTE, false, null, 1, -1));
        assertEquals(Result.NO_ROW, send(HubAction.INVEST_SHARE_PICK, false, STAFF, 0, 0));
        assertEquals(Result.NO_ROW, send(HubAction.INVEST_SHARE_CANCEL, false, COMPANY, 0, 0));
        assertEquals(Result.NO_ROW, send(HubAction.COMPANY_ORDER_CANCEL, false, UUID.randomUUID(), 0, 0));
        assertTrue(calls.calls.isEmpty());
    }

    @Test void nothingIsTradedWhileTheEconomyIsFrozen() {
        for (HubAction action : List.of(HubAction.COMPANY_LIST, HubAction.COMPANY_BUY_BACK, HubAction.INVEST_SHARE_BUY,
                HubAction.INVEST_SHARE_SELL)) {
            assertEquals(Result.FROZEN, send(action, true, null, 5, 100), action.name());
            assertTrue(calls.calls.isEmpty());
        }
    }

    // --- pages -------------------------------------------------------------------------------

    private static final ShareViews.Facts FACTS = new ShareViews.Facts(0L, 100L, 100L, 80L, 120L, 120_000L, 1_200, 150L,
            60L, 90L, 100L);

    private static List<SharePages.OrderLine> orders(int count) {
        List<SharePages.OrderLine> out = new ArrayList<>();
        for (int index = 0; index < count; index++) out.add(new SharePages.OrderLine(100L + index, index % 2 == 0,
                10 + index, 90L + index, 60_000L, index == 1));
        return out;
    }

    private static Map<String, Long> facts(boolean vote) {
        Map<String, Long> out = new LinkedHashMap<>();
        SharePages.putFacts(out, FACTS, false);
        SharePages.putOwn(out, new ShareViews.Own(40, 30, true, 5_000L, 260, List.of()), 1_000L);
        if (vote) SharePages.putVote(out, null, 0L);
        return out;
    }

    private static HubPages.Built trade(List<ShareViews.Level> sellers, List<ShareViews.Level> buyers,
            List<SharePages.OrderLine> orders) {
        InvestPages.CompanyTrade trade = new InvestPages.CompanyTrade(COMPANY, "Iron Star", 0x070409, 900L, facts(true),
                sellers, buyers, orders);
        return InvestPages.build(view(HubAction.InvestView.COMPANY,
                new InvestPages.Players(true, List.of(), trade)), 0L);
    }

    private static InvestPages.InvestView view(HubAction.InvestView view, InvestPages.Players players) {
        return new InvestPages.InvestView(false, view, true, List.of(), List.of(), List.of(), List.of(), null, 0L, false,
                null, null, null, null, players);
    }

    @Test void theHighestBuyBackPriceStaysInsideTodaysLimits() {
        assertEquals(100L, FACTS.highestBuyBack());
        assertEquals(120L, new ShareViews.Facts(0L, 100L, 200L, 80L, 120L, 1L, 1_200, 0L, 0L, 0L, 200L).highestBuyBack());
        // A share is worth less than the lowest price of the day: no price would do.
        assertEquals(0L, new ShareViews.Facts(0L, 100L, 10L, 80L, 120L, 1L, 1_200, 0L, 0L, 0L, 10L).highestBuyBack());
    }

    @Test void theListShowsSixCompaniesAPageAndAMarkForAWaitingVote() {
        List<InvestPages.CompanyLine> lines = new ArrayList<>();
        for (int index = 0; index < 8; index++) lines.add(new InvestPages.CompanyLine(new UUID(7L, index), "Firm " + index,
                index, 10L + index, 1_000L, index, index == 2));
        InvestPages.Players players = new InvestPages.Players(true, lines, null);
        HubPages.Built first = InvestPages.build(view(HubAction.InvestView.COMPANIES, players), 0L);
        assertEquals(6, first.page().rows().size());
        assertEquals(2, first.page().pageCount());
        assertEquals(8L, first.page().number(InvestPages.PLAYERS, 0L));
        HubPage.Row third = first.page().rows().get(2);
        assertEquals(List.of("Firm 2"), third.args());
        assertEquals(List.of(2L, 12L, 1_000L, 2L), java.util.Arrays.stream(third.nums()).boxed().toList());
        assertEquals(InvestPages.FLAG_VOTE, third.flags());
        assertEquals(RowRef.Kind.SHARE_COMPANY, first.refs().get(third.id()).kind());
        assertEquals(2, InvestPages.build(view(HubAction.InvestView.COMPANIES, players), 9L).page().rows().size());
    }

    @Test void noCompaniesLeaveAnEmptyPageAndAMissingOneGoesBackToTheList() {
        HubPages.Built empty = InvestPages.build(view(HubAction.InvestView.COMPANY,
                new InvestPages.Players(true, List.of(), null)), 0L);
        assertTrue(empty.page().rows().isEmpty());
        assertEquals((long) HubAction.InvestView.COMPANIES.ordinal(), empty.page().number(InvestPages.VIEW, -1L));
        HubPages.Built products = InvestPages.build(view(HubAction.InvestView.PRODUCTS, InvestPages.Players.NONE), 0L);
        assertEquals(0L, products.page().number(InvestPages.PLAYERS_ON, -1L));
    }

    @Test void theTradePageListsOffersBidsAndTheViewersOwnOrders() {
        HubPages.Built built = trade(List.of(new ShareViews.Level(100L, 90L), new ShareViews.Level(105L, 60L)),
                List.of(new ShareViews.Level(95L, 60L)), orders(5));
        List<String> titles = built.page().rows().stream().map(HubPage.Row::title).toList();
        assertEquals(List.of(SharePages.ROW_SELLERS, SharePages.ROW_SELLERS, SharePages.ROW_BUYERS, SharePages.ROW_ORDER,
                SharePages.ROW_ORDER, SharePages.ROW_ORDER, SharePages.ROW_ORDER, SharePages.ROW_ORDER), titles);
        HubPage.Row waiting = built.page().rows().get(4);
        assertEquals(SharePages.FLAG_WAITING, waiting.flags() & SharePages.FLAG_WAITING);
        assertEquals("101", built.refs().get(waiting.id()).item());
        // Only an own order can be cancelled: an offer of somebody else leads nowhere.
        for (HubPage.Row row : built.page().rows()) {
            RowRef ref = built.refs().get(row.id());
            assertEquals(row.title().equals(SharePages.ROW_ORDER), ref != null && ref.kind() == RowRef.Kind.SHARE_ORDER);
        }
        assertEquals(4_000L, built.page().number(SharePages.LOCK_LEFT, 0L));
        assertEquals("Iron Star", built.page().key(InvestPages.S_NAME));
    }

    /** The session adds six numbers of its own to every page, and a page holds forty. */
    @Test void everyPageHasRoomForTheSessionsOwnNumbers() {
        HubPages.Built built = trade(List.of(), List.of(), orders(5));
        Map<String, Long> withVote = new LinkedHashMap<>(built.page().numbers());
        for (String one : List.of(SharePages.VOTE, SharePages.VOTE_LEFT, SharePages.VOTE_YES, SharePages.VOTE_NO,
                SharePages.VOTE_MINE, SharePages.VOTE_SHARES, SharePages.VOTE_PRICE)) withVote.put(one, 1L);
        assertTrue(withVote.size() <= HubPage.MAX_HEADER_NUMBERS - 6, withVote.size() + " numbers");
    }

    @Test void theCompanysOwnOrdersArePaged() {
        CompanyPages.CompanyView shares = new CompanyPages.CompanyView(HubAction.CompanyView.SHARES, COMPANY, "Iron Star",
                "", facts(true), List.of(), List.of(), List.of(), List.of(), List.of(), orders(5));
        HubPages.Built first = CompanyPages.build(shares, 0);
        assertEquals(CompanyPages.ORDER_ROWS, first.page().rows().size());
        assertEquals(2, first.page().pageCount());
        assertEquals(2, CompanyPages.build(shares, 1).page().rows().size());
        for (RowRef ref : first.refs().values()) assertEquals(RowRef.Kind.SHARE_ORDER, ref.kind());
    }

    @Test void onlyTheRightPeopleSendForTheCompany() {
        for (HubAction action : List.of(HubAction.COMPANY_LIST, HubAction.COMPANY_ISSUE_VOTE, HubAction.COMPANY_BUY_BACK,
                HubAction.COMPANY_ORDER_CANCEL)) {
            CompanyPermission needs = action.needs();
            // The market itself asks for the right; a right named here must at least keep workers out.
            if (needs != null) assertTrue(!needs.allows(CompanyRole.WORKER), action.name());
        }
    }

    @Test void aShareOfTheCompanyIsRoundedDown() {
        assertEquals(33L, SharePages.percent(500, 1_500));
        assertEquals(0L, SharePages.percent(0, 1_500));
        assertEquals(0L, SharePages.percent(5, 0));
        assertEquals(100L, SharePages.percent(1_000, 1_000));
    }

    @Test void anOrderThatCannotBePlacedSaysWhy() {
        assertEquals("", SharePages.tradeProblem(0, 0, 10, 100, 0), "nothing typed yet");
        assertEquals("", SharePages.tradeProblem(10, 100, 10, 100, 0), "can be bought");
        assertEquals(SharePages.TOO_MANY, SharePages.tradeProblem(11, 110, 10, 1_000, 0));
        assertEquals(SharePages.TOO_DEAR, SharePages.tradeProblem(10, 101, 10, 100, 0));
        assertEquals("", SharePages.tradeProblem(11, 110, 10, 100, 11), "can still be sold");
    }
}
