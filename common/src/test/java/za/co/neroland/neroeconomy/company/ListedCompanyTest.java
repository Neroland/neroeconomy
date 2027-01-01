package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static za.co.neroland.neroeconomy.company.CompanyWorld.DAY;
import static za.co.neroland.neroeconomy.company.CompanyWorld.RULES;

import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.goods.Lot;

/** What listing changes about a company: its votes, how it closes and what an erasure leaves of it. */
class ListedCompanyTest {
    private final ListedWorld world = new ListedWorld();
    private final UUID ada = world.ada;
    private final UUID ben = world.ben;
    private final UUID cleo = world.cleo;
    private final UUID dora = world.dora;
    private final UUID id = world.id;

    @AfterEach void done() { world.done(); }

    private CompanySection companies() { return world.companies(); }
    private CompanySection.VoteView vote(UUID viewer) { return companies().vote(world.company(), viewer); }
    private void cast(UUID who, boolean yes) { world.ok(world.castVote(id, who, yes)); }

    /** Listed, with Cleo holding 100 new shares of 1,100. */
    private void traded() {
        world.list(200);
        world.buy(cleo, 100, 100L);
        world.ok(world.cancelFirst(id, ada));
    }

    // --- votes -------------------------------------------------------------------------------

    @Test void onlyAVoteBringsNewShares() {
        world.refused(CompanyResult.NOT_LISTED, companies().callIssueVote(id, ada, 50, 110L, RULES, world.now));
        traded();
        world.refused(CompanyResult.NOT_ALLOWED, companies().callIssueVote(id, ben, 50, 110L, RULES, world.now));
        world.refused(CompanyResult.OUTSIDE_LIMITS, companies().callIssueVote(id, ada, 50, 130L, RULES, world.now));
        world.refused(CompanyResult.TOO_MUCH, companies().callIssueVote(id, ada, 1_101, 110L, RULES, world.now));
        world.ok(companies().callIssueVote(id, ada, 50, 110L, RULES, world.now));
        world.refused(CompanyResult.VOTE_RUNNING, companies().callIssueVote(id, ada, 50, 110L, RULES, world.now));
        world.refused(CompanyResult.VOTE_RUNNING, companies().callCloseVote(id, ada, RULES, world.now));
        world.refused(CompanyResult.NO_SHARES, world.castVote(id, dora, true));
        cast(ada, true);
        cast(ben, false);
        cast(cleo, false);
        assertEquals(new CompanySection.VoteView(vote(cleo).id(), Company.VoteKind.ISSUE, null, 50, 110L, world.now + 3L * DAY, 600L,
                500L, false), vote(cleo));
        assertNull(vote(dora).mine());
        world.reload();
        world.days(2);
        assertNotNull(vote(ada));
        assertEquals(0L, world.facts().newShares());
        world.days(1);
        assertNull(vote(ada));
        assertEquals(50L, world.facts().newShares());
        world.buy(dora, 50, 110L);
        assertEquals(1_150, world.company().totalShares());
    }

    @Test void anAnswerCountsOnlyForTheVoteItWasGivenTo() {
        world.listEmpty();
        world.ok(companies().callIssueVote(id, ada, 50, 100L, RULES, world.now));
        long seen = vote(ben).id();
        world.days(3);
        world.refused(CompanyResult.NO_VOTE, companies().castVote(id, ben, seen, true));
        world.ok(companies().callCloseVote(id, ada, RULES, world.now));
        world.refused(CompanyResult.VOTE_CHANGED, companies().castVote(id, ben, seen, true));
        assertNull(vote(ben).mine());
        world.ok(companies().castVote(id, ben, vote(ben).id(), true));
    }

    @Test void anIssueIsCutToWhatIsAllowedWhenTheVoteEnds() {
        world.payIn(90_000L);
        world.listEmpty();
        world.ok(companies().callIssueVote(id, ada, 1_000, 100L, RULES, world.now));
        cast(ada, true);
        // By then the company has bought some of its shares back, so that fewer new ones are allowed.
        world.days(2);
        world.ok(world.market().buyBack(id, ada, 50, 100L, world.now));
        world.later(6L * DAY);
        world.sell(ben, 50, 100L);
        world.step();
        assertEquals(950, world.company().totalShares());
        assertEquals(950L, world.facts().newShares());
    }

    @Test void withNoSharesLeftTheOwnerClosesWithoutAVote() {
        world.listEmpty();
        world.company().shares.clear();
        assertEquals(0, world.company().totalShares());
        assertEquals(0L, world.facts().worth());
        world.step();
        world.refused(CompanyResult.NOT_ALLOWED, companies().close(id, ben, false, world.windUp()));
        world.ok(companies().close(id, ada, false, world.windUp()));
        assertNull(world.company());
    }

    @Test void aVoteNeedsMoreThanHalfOfWhatWasCast() {
        world.listEmpty();
        world.ok(companies().callIssueVote(id, ada, 50, 100L, RULES, world.now));
        world.days(3);
        assertEquals(0L, world.facts().newShares());
        // 600 against 400 first; but what counts is who holds the shares when the vote ends.
        world.days(5);
        world.ok(companies().callIssueVote(id, ada, 50, 100L, RULES, world.now));
        cast(ada, true);
        cast(ben, false);
        world.sell(ada, 200, 100L);
        world.buy(cleo, 200, 100L);
        world.days(3);
        assertEquals(0L, world.facts().newShares());
    }

    @Test void anIssueEndsABuyBackThatIsStillOpen() {
        world.payIn(90_000L);
        traded();
        world.ok(companies().callIssueVote(id, ada, 50, 100L, RULES, world.now));
        cast(ada, true);
        long funds = world.funds(id);
        world.ok(world.market().buyBack(id, ada, 10, 90L, world.now));
        world.days(3);
        assertEquals(funds, world.funds(id));
        assertEquals(50L, world.facts().newShares());
    }

    @Test void aListedCompanyIsHandedOverByVoteAlone() {
        world.listEmpty();
        world.refused(CompanyResult.NEEDS_VOTE,
                companies().invite(id, ada, ben, CompanyRole.OWNER, false, RULES, world.now));
        // Without the owner being away only the owner may ask.
        world.refused(CompanyResult.OWNER_NOT_AWAY, companies().callVote(id, ben, ben, RULES, world.now));
        world.refused(CompanyResult.NOT_ALLOWED, companies().callVote(id, ada, cleo, RULES, world.now));
        world.ok(companies().callVote(id, ada, ben, RULES, world.now));
        cast(ada, true);
        // The owner is online the whole time, and the vote still goes on.
        world.days(3);
        assertEquals(ben, world.company().owner());
        assertEquals(CompanyRole.MANAGER, world.company().role(ada));
    }

    @Test void aVoteBecauseTheOwnerIsAwayEndsWhenTheyComeBack() {
        world.listEmpty();
        world.later(30L * DAY);
        world.ok(companies().callVote(id, ben, ben, RULES, world.now));
        companies().online(java.util.List.of(ada), 1, RULES, world.now);
        assertNull(vote(ben));
    }

    @Test void anInvitationToOwnFromBeforeTheListingIsGone() {
        world.ok(companies().invite(id, ada, ben, CompanyRole.OWNER, false, RULES, world.now));
        world.listEmpty();
        world.refused(CompanyResult.NO_INVITE, companies().accept(id, ben, 0L, RULES, world.now));
        assertEquals(ada, world.company().owner());
    }

    @Test void votesStandStillWhileListingIsOff() {
        world.listEmpty();
        world.ok(companies().callCloseVote(id, ada, RULES, world.now));
        cast(ada, true);
        world.rules(ListedWorld.CLOSED);
        world.refused(CompanyResult.TRADING_OFF, world.castVote(id, ben, true));
        world.days(10);
        assertNotNull(vote(ada));
        world.rules(ListedWorld.OPEN);
        world.step();
        assertNull(world.company());
    }

    @Test void aVoteSavedBeforeThereWereKindsIsOneForANewOwner() {
        world.later(30L * DAY);
        world.ok(companies().callVote(id, ben, ben, RULES, world.now));
        cast(ben, true);
        JsonObject saved = Company.Vote.CODEC.encodeStart(JsonOps.INSTANCE, world.company().vote).getOrThrow()
                .getAsJsonObject();
        for (String later : new String[] {"kind", "shares", "price", "away"}) saved.remove(later);
        Company.Vote read = Company.Vote.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
        assertEquals(Company.VoteKind.OWNER, read.kind);
        assertEquals(ben, read.candidate);
        assertTrue(read.away);
        assertTrue(read.votes.get(ben));
        world.company().vote = read;
        world.later(3L * DAY);
        world.step();
        assertEquals(ben, world.company().owner());
    }

    // --- closing -----------------------------------------------------------------------------

    @Test void onlyTheShareholdersCloseAListedCompany() {
        world.payIn(90_000L);
        traded();
        world.refused(CompanyResult.NEEDS_VOTE, companies().close(id, ada, false, world.windUp()));
        world.refused(CompanyResult.NOT_ALLOWED, companies().callCloseVote(id, ben, RULES, world.now));
        world.ok(companies().callCloseVote(id, ada, RULES, world.now));
        cast(ada, true);
        cast(ben, true);
        world.sell(cleo, 50, 110L);
        world.buy(dora, 20, 90L);
        world.ok(world.market().buyBack(id, ada, 10, 85L, world.now));
        world.stockCompany(id, new Lot(CompanyWorld.DIAMOND, 7, Lot.PRISTINE));
        long cleoBefore = world.balance(cleo);
        long doraBefore = world.balance(dora);
        long benBefore = world.balance(ben);
        world.days(3);
        assertNull(world.company());
        assertFalse(world.market().isListed(id));
        assertEquals(0L, world.escrow());
        // 110,000 credits over 1,100 shares; Dora has her order back.
        assertEquals(10_000L, world.balance(cleo) - cleoBefore);
        assertEquals(40_000L, world.balance(ben) - benBefore);
        assertEquals(1_800L, world.balance(dora) - doraBefore);
        assertEquals(7L, world.held(ada, CompanyWorld.DIAMOND));
        assertNoRows(world.market());
    }

    /** Everybody gets their part to the credit; less than one credit a holder is left for the largest one. */
    @Test void aClosingCompanyDividesEvenLessThanOneCreditAShare() {
        traded();
        world.payIn(10L);
        long adaBefore = world.balance(ada);
        long benBefore = world.balance(ben);
        long cleoBefore = world.balance(cleo);
        world.ok(companies().close(id, null, true, world.windUp()));
        // 20,010 credits over 1,100 shares is 18.19 a share.
        assertEquals(1_819L, world.balance(cleo) - cleoBefore);
        assertEquals(7_276L, world.balance(ben) - benBefore);
        assertEquals(10_915L, world.balance(ada) - adaBefore);
        assertEquals(3_333L, CompanySection.part(10_000L, 1L, 3L));
        assertEquals(Long.MAX_VALUE, CompanySection.part(Long.MAX_VALUE, 1_000L, 1_000L));
    }

    @Test void anOperatorClosesWithoutAVoteEvenWhileListingIsOff() {
        traded();
        world.buy(dora, 20, 90L);
        world.rules(ListedWorld.CLOSED);
        world.ok(companies().close(id, null, true, world.windUp()));
        assertNull(world.company());
        assertEquals(100_000L, world.balance(dora));
    }

    @Test void anOwnerWhoStaysAwayForNinetyDaysClosesIt() {
        traded();
        world.later(90L * DAY);
        world.step();
        assertNull(world.company());
        assertEquals(0L, world.escrow());
    }

    // --- erasure and export ------------------------------------------------------------------

    @Test void erasingAShareholderTakesTheirOrdersAndShares() {
        traded();
        world.sell(cleo, 50, 110L);
        world.buy(cleo, 10, 90L);
        world.buy(dora, 10, 90L);
        world.ok(companies().callCloseVote(id, ada, RULES, world.now));
        cast(cleo, true);
        assertTrue(world.saved().contains(cleo.toString()));
        companies().forgetPlayer(cleo, world.windUp(), world.now);
        world.sound();
        assertEquals(900L, world.escrow());
        assertEquals(90_000L, world.balance(cleo));
        assertEquals(1_000, world.company().totalShares());
        assertEquals(0L, vote(ada).yes());
        assertFalse(world.saved().contains(cleo.toString()));
        assertEquals(0, world.market().exportFor(cleo).size());
    }

    @Test void erasingTheOwnerHandsTheCompanyOnAndForgetsTheFounder() {
        traded();
        companies().forgetPlayer(ada, world.windUp(), world.now);
        world.sound();
        assertEquals(ben, world.company().owner());
        assertTrue(world.market().isListed(id));
        assertFalse(world.saved().contains(ada.toString()));
        assertEquals(500, world.company().totalShares());
    }

    @Test void erasingTheLastHolderClosesItAndPaysOpenOrdersBack() {
        world.listEmpty();
        world.buy(dora, 10, 90L);
        companies().forgetPlayer(ben, world.windUp(), world.now);
        companies().forgetPlayer(ada, world.windUp(), world.now);
        world.sound();
        assertNull(world.company());
        assertEquals(100_000L, world.balance(dora));
        assertNoRows(world.market());
    }

    @Test void theExportHoldsOnlyOnesOwn() {
        traded();
        world.buy(dora, 10, 90L);
        String own = world.market().exportFor(dora).toString();
        assertTrue(own.contains("\"side\":\"buy\""));
        assertTrue(own.contains("\"shares\":10"));
        assertFalse(own.contains(cleo.toString()));
        assertFalse(own.contains("founder"));
        assertTrue(world.market().exportFor(ben).toString().contains("\"founder\":true"));
        assertEquals(0, world.market().exportFor(world.elsa).size());
    }

    /** Nothing is left about any company; only the order counter goes on. */
    private static void assertNoRows(za.co.neroland.neroeconomy.company.shares.ShareMarket market) {
        String saved = za.co.neroland.neroeconomy.company.shares.ShareMarket.CODEC
                .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, market).getOrThrow().toString();
        assertTrue(saved.contains("\"rows\":[]"), saved);
    }
}
