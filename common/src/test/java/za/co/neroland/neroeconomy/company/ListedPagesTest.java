package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.hub.CompanyPages;
import za.co.neroland.neroeconomy.hub.HubAction;
import za.co.neroland.neroeconomy.hub.HubPages;
import za.co.neroland.neroeconomy.hub.InvestPages;
import za.co.neroland.neroeconomy.hub.SharePages;

/** The stock market pages over a real market: what a viewer is sent about everybody else is nothing but sums. */
class ListedPagesTest {
    private final ListedWorld world = new ListedWorld();

    private HubPages.Built trade(UUID viewer) {
        Map<String, Long> facts = new LinkedHashMap<>();
        SharePages.putFacts(facts, world.facts(), false);
        SharePages.putOwn(facts, world.own(viewer), world.now);
        SharePages.putVote(facts, world.companies().vote(world.company(), viewer), world.now);
        InvestPages.CompanyTrade trade = new InvestPages.CompanyTrade(world.id, "Iron Works", 1, 50L, facts,
                world.market().levels(world.id, false, SharePages.LEVELS, world.now),
                world.market().levels(world.id, true, SharePages.LEVELS, world.now),
                SharePages.orders(world.own(viewer), world.now));
        return InvestPages.build(new InvestPages.InvestView(false, HubAction.InvestView.COMPANY, true, List.of(),
                List.of(), List.of(), List.of(), null, 0L, false, null, null, null, null,
                new InvestPages.Players(true, List.of(), trade)), 0L);
    }

    @Test void nobodyElseIsOnTheTradePage() {
        world.list(200);
        world.buy(world.cleo, 50, 100L);
        world.buy(world.dora, 30, 95L);
        world.buy(world.elsa, 20, 95L);
        for (UUID viewer : List.of(world.ada, world.cleo, world.dora, world.elsa)) {
            HubPages.Built built = trade(viewer);
            String sent = built.page() + " " + built.page().numbers() + built.page().keys();
            for (UUID player : List.of(world.ada, world.ben, world.cleo, world.dora, world.elsa)) {
                assertFalse(sent.contains(player.toString()));
                assertFalse(built.refs().containsKey(player));
            }
            long bids = built.page().rows().stream().filter(row -> row.title().equals(SharePages.ROW_BUYERS)).count();
            assertEquals(1L, bids, "two bids at one price are one line");
            long own = built.page().rows().stream().filter(row -> row.title().equals(SharePages.ROW_ORDER)).count();
            assertEquals(viewer.equals(world.dora) || viewer.equals(world.elsa) ? 1L : 0L, own);
        }
        assertEquals(50L, trade(world.cleo).page().number(SharePages.HELD, 0L));
        assertEquals(0L, trade(world.elsa).page().number(SharePages.HELD, -1L));
    }

    @Test void aVoteShowsItsCountAndOnlyTheViewersOwnAnswer() {
        world.list(200);
        world.buy(world.cleo, 50, 100L);
        world.ok(world.companies().callIssueVote(world.id, world.ada, 100, 110L, CompanyWorld.RULES, world.now));
        Map<String, Long> facts = new LinkedHashMap<>();
        SharePages.putVote(facts, world.companies().vote(world.company(), world.cleo), world.now);
        assertEquals((long) SharePages.VOTE_ISSUE, facts.get(SharePages.VOTE));
        assertEquals(100L, facts.get(SharePages.VOTE_SHARES));
        assertEquals(110L, facts.get(SharePages.VOTE_PRICE));
        assertTrue(facts.get(SharePages.VOTE_LEFT) > 0L);
        assertEquals(0L, facts.get(SharePages.VOTE_MINE));
        HubPages.Built built = trade(world.cleo);
        assertTrue(built.page().numbers().size() <= 34, built.page().numbers().size() + " numbers");
    }

    @Test void theBarHasThreeLines() {
        world.rules(new za.co.neroland.neroeconomy.company.shares.ShareRules(true, 14, 10_000L, 5, 20, 1_000L));
        Map<String, Long> facts = new LinkedHashMap<>();
        SharePages.putBar(facts, world.market().bar(world.id, world.now), 1_000, false);
        assertEquals(0L, facts.get(SharePages.LISTED));
        assertEquals(14L, facts.get(SharePages.DAYS_NEEDED));
        assertEquals(10_000L, facts.get(SharePages.SALES_NEEDED));
        assertEquals(5L, facts.get(SharePages.CUSTOMERS_NEEDED));
        HubPages.Built page = CompanyPages.build(new CompanyPages.CompanyView(HubAction.CompanyView.SHARES, world.id,
                "Iron Works", "", facts, List.of(), List.of(), List.of(), List.of(), List.of()), 0);
        assertTrue(page.page().rows().isEmpty());
    }
}
