package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static za.co.neroland.neroeconomy.company.CompanyWorld.DAY;
import static za.co.neroland.neroeconomy.company.CompanyWorld.OFF;
import static za.co.neroland.neroeconomy.company.CompanyWorld.RULES;

import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.mojang.serialization.JsonOps;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.economy.EconomyHealth;

/** Companies against a real store: every test ends with both ledger invariants holding. */
class CompanySectionTest {
    private final CompanyWorld world = new CompanyWorld();
    private final UUID ada = world.player(1, 10_000L);
    private final UUID ben = world.player(2, 10_000L);
    private final UUID cy = world.player(3, 10_000L);
    private final UUID dee = world.player(4, 10_000L);

    @AfterEach void done() {
        EconomyHealth.clear();
        world.done();
    }

    private CompanySection companies() { return world.companies(); }

    private CompanyResult tryFound(UUID who, String name, long capital, CompanyRules rules) {
        return companies().found(who, name, CompanyLogo.DEFAULT, capital, rules, new UUID(5L, name.hashCode()), world.now).result();
    }

    // --- founding ------------------------------------------------------------------------

    @Test void foundingCostsTheFeeAndOpensTheAccount() {
        long reserve = world.reserve();
        UUID id = world.found(ada, "  Iron   Works ", 3_000L);
        Company company = world.get(id);
        assertEquals("Iron Works", company.name());
        assertEquals(3_000L, world.funds(id));
        assertEquals(6_000L, world.balance(ada));
        assertEquals(reserve + 1_000L, world.reserve());
        assertEquals(CompanyRole.OWNER, company.role(ada));
        assertEquals(1_000, company.shares(ada));
        // Capital is not income.
        assertEquals(0L, company.total().income());
    }

    @Test void foundingIsRefusedWithoutTakingAnything() {
        assertEquals(CompanyResult.DISABLED, tryFound(ada, "Iron Works", 2_000L, OFF));
        assertEquals(CompanyResult.TOO_LITTLE_CAPITAL, tryFound(ada, "Iron Works", 1_999L, RULES));
        assertEquals(CompanyResult.NO_CREDITS, tryFound(ada, "Iron Works", 9_001L, RULES));
        assertEquals(CompanyResult.NO_CREDITS, tryFound(ada, "Iron Works", Long.MAX_VALUE, RULES));
        assertEquals(CompanyResult.BAD_NAME, tryFound(ada, "ab", 2_000L, RULES));
        world.found(ada, "Iron Works", 2_000L);
        assertEquals(CompanyResult.OWNS_ENOUGH, tryFound(ada, "Second", 2_000L, RULES));
        assertEquals(CompanyResult.NAME_TAKEN, tryFound(ben, "iron works", 2_000L, RULES));
        assertEquals(10_000L, world.balance(ben));
        // Starting credits that are still locked found nothing.
        UUID fresh = world.newcomer(9);
        assertEquals(CompanyResult.NO_CREDITS,
                tryFound(fresh, "Fresh Start", 50L, new CompanyRules(true, 0L, 1L, 1, 3, 16, 1_000L, List.of())));
        assertEquals(100L, world.balance(fresh));
        assertEquals(1, companies().all().size());
    }

    @Test void namesAreFiltered() {
        List<String> blocked = List.of("rude");
        assertEquals("Iron-Works 2", CompanyNames.clean("Iron-Works  2", blocked));
        for (String bad : new String[] {null, "", "  a ", "x".repeat(25), "\u00a7cRed Name", "So RUDE Inc"})
            assertNull(CompanyNames.clean(bad, blocked), String.valueOf(bad));
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.found(ben, "Gold Works", 2_000L);
        assertEquals(CompanyResult.NAME_TAKEN, companies().rename(id, ada, false, "GOLD WORKS", RULES));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().rename(id, ben, false, "Other", RULES));
        assertEquals(CompanyResult.OK, companies().rename(id, ada, false, "IRON WORKS", RULES));
        assertEquals(CompanyResult.OK, companies().rename(id, ben, true, "Plain Name", RULES));
        assertEquals("Plain Name", world.get(id).name());
    }

    // --- staff ---------------------------------------------------------------------------

    @Test void onlyAnInvitationLetsSomebodyIn() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        assertEquals(CompanyResult.NO_INVITE, companies().accept(id, ben, 0L, RULES, world.now));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().invite(id, ben, cy, CompanyRole.WORKER, false, RULES, world.now));
        world.hire(id, ben, CompanyRole.MANAGER);
        assertEquals(CompanyResult.ALREADY_STAFF, companies().invite(id, ada, ben, CompanyRole.WORKER, false, RULES, world.now));
        // A manager brings in workers and nobody else.
        assertEquals(CompanyResult.OK, companies().invite(id, ben, cy, CompanyRole.WORKER, false, RULES, world.now));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().invite(id, ben, dee, CompanyRole.MANAGER, false, RULES, world.now));
        assertEquals(1, companies().invitesOf(cy, world.now).size());
        assertEquals(CompanyResult.OK, companies().decline(id, cy));
        assertEquals(CompanyResult.NO_INVITE, companies().accept(id, cy, 0L, RULES, world.now));
        // An invitation does not wait for ever.
        companies().invite(id, ben, cy, CompanyRole.WORKER, false, RULES, world.now);
        world.now += CompanyRules.INVITE_DAYS * DAY;
        assertEquals(CompanyResult.NO_INVITE, companies().accept(id, cy, 0L, RULES, world.now));
        assertEquals(1, world.get(id).invites().size());
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(List.of(), world.get(id).invites());
    }

    @Test void rolesSayWhatSomebodyMayDo() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.hire(id, cy, CompanyRole.WORKER);
        for (CompanyPermission what : CompanyPermission.values()) {
            boolean worker = List.of(CompanyPermission.VIEW, CompanyPermission.STOCK, CompanyPermission.TAKE_GOODS,
                    CompanyPermission.STAFF_JOB).contains(what);
            assertTrue(companies().may(id, ada, what));
            assertEquals(what != CompanyPermission.OWN, companies().may(id, ben, what), what.name());
            assertEquals(worker, companies().may(id, cy, what), what.name());
            assertFalse(companies().may(id, dee, what));
        }
        assertEquals(CompanyResult.NOT_ALLOWED, companies().setRole(id, ben, cy, CompanyRole.MANAGER));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().setRole(id, ada, cy, CompanyRole.OWNER));
        assertEquals(CompanyResult.OK, companies().setRole(id, ada, cy, CompanyRole.MANAGER));
        // Managers do not dismiss each other, the owner does not just walk out, anybody else may leave.
        assertEquals(CompanyResult.NOT_ALLOWED, companies().remove(id, ben, cy));
        assertEquals(CompanyResult.OWNER_MUST_HAND_OVER, companies().remove(id, ada, ada));
        assertEquals(CompanyResult.OK, companies().remove(id, cy, cy));
        assertEquals(CompanyResult.OK, companies().remove(id, ada, ben));
        assertEquals(1, world.get(id).staffCount());
    }

    @Test void theLimitsOnCompaniesAndStaffHold() {
        CompanyRules small = new CompanyRules(true, 0L, 1L, 1, 1, 2, 1_000L, List.of());
        UUID id = world.found(ada, "Iron Works", 2_000L);
        companies().invite(id, ada, ben, CompanyRole.WORKER, false, small, world.now);
        companies().invite(id, ada, cy, CompanyRole.WORKER, false, small, world.now);
        assertEquals(CompanyResult.OK, companies().accept(id, ben, 0L, small, world.now));
        assertEquals(CompanyResult.STAFF_FULL, companies().accept(id, cy, 0L, small, world.now));
        assertEquals(CompanyResult.WORKS_ENOUGH, tryFound(ben, "Gold Works", 2_000L, small));
        for (int i = 0; i < CompanyRules.MOST_INVITES - 1; i++)
            assertEquals(CompanyResult.OK,
                    companies().invite(id, ada, new UUID(50L, i), CompanyRole.WORKER, false, RULES, world.now));
        assertEquals(CompanyResult.TOO_MUCH,
                companies().invite(id, ada, new UUID(51L, 0L), CompanyRole.WORKER, false, RULES, world.now));
    }

    @Test void coFoundersPayInForAWeekAndShareByIt() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        assertEquals(750, world.get(id).shares(ada));
        assertEquals(250, world.get(id).shares(ben));
        assertEquals(4_000L, world.funds(id));
        assertEquals(9_000L, world.balance(ben));
        companies().invite(id, ada, cy, CompanyRole.WORKER, true, RULES, world.now);
        assertEquals(CompanyResult.TOO_LITTLE, companies().accept(id, cy, 0L, RULES, world.now));
        assertEquals(CompanyResult.NO_CREDITS, companies().accept(id, cy, 10_001L, RULES, world.now));
        // A dismissed co-founder keeps what they paid for.
        companies().remove(id, ada, ben);
        assertEquals(250, world.get(id).shares(ben));
        assertEquals(List.of(world.get(id)), companies().sharesOnly(ben));
        world.now += CompanyRules.FOUNDING_DAYS * DAY;
        assertEquals(CompanyResult.FOUNDING_OVER, companies().invite(id, ada, dee, CompanyRole.WORKER, true, RULES, world.now));
        assertEquals(CompanyResult.NO_INVITE, companies().accept(id, cy, 1_000L, RULES, world.now));
        assertEquals(1_000, world.get(id).totalShares());
    }

    @Test void handingOverNeedsTheOtherSideToAgree() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.WORKER);
        assertEquals(CompanyResult.NOT_ALLOWED, companies().invite(id, ada, cy, CompanyRole.OWNER, false, RULES, world.now));
        assertEquals(CompanyResult.OK, companies().invite(id, ada, ben, CompanyRole.OWNER, false, RULES, world.now));
        assertEquals(CompanyRole.OWNER, world.get(id).role(ada));
        assertEquals(CompanyResult.OK, companies().accept(id, ben, 0L, RULES, world.now));
        assertEquals(CompanyRole.OWNER, world.get(id).role(ben));
        assertEquals(CompanyRole.MANAGER, world.get(id).role(ada));
        assertEquals(List.of(), world.get(id).invites());
    }

    // --- limits and money ----------------------------------------------------------------

    @Test void dailyLimitsStartAfreshTheNextDay() {
        UUID id = world.found(ada, "Iron Works", 5_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.hire(id, cy, CompanyRole.WORKER);
        assertEquals(CompanyResult.NOT_ALLOWED, companies().setLimits(id, ben, 10, 100L));
        assertEquals(CompanyResult.TOO_MUCH, companies().setLimits(id, ada, -1, 100L));
        assertEquals(CompanyResult.OK, companies().setLimits(id, ada, 10, 100L));
        Company company = world.get(id);
        companies().tookItems(company, cy, 7, world.now);
        assertEquals(3L, companies().itemsLeft(company, cy, world.now));
        companies().tookItems(company, cy, 7, world.now);
        assertEquals(0L, companies().itemsLeft(company, cy, world.now));
        assertEquals(Long.MAX_VALUE, companies().itemsLeft(company, ben, world.now));
        assertEquals(0L, companies().itemsLeft(company, dee, world.now));
        companies().spent(company, ben, 60L, world.now);
        assertEquals(40L, companies().creditsLeft(company, ben, world.now));
        assertEquals(5_000L, companies().creditsLeft(company, ada, world.now));
        assertEquals(0L, companies().creditsLeft(company, cy, world.now));
        world.now += DAY;
        assertEquals(10L, companies().itemsLeft(company, cy, world.now));
        assertEquals(100L, companies().creditsLeft(company, ben, world.now));
    }

    @Test void aWageIsEarnedOncePerDayAfterHalfAnHour() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.WORKER);
        assertEquals(CompanyResult.TOO_MUCH, companies().setWage(id, ada, ben, 1_001L, RULES));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().setWage(id, ben, ben, 10L, RULES));
        assertEquals(CompanyResult.OK, companies().setWage(id, ada, ben, 300L, RULES));
        for (int minute = 1; minute < 30; minute++) companies().online(List.of(ben), 60, RULES, world.now);
        assertEquals(10_000L, world.balance(ben));
        for (int minute = 0; minute < 90; minute++) companies().online(List.of(ben), 60, RULES, world.now);
        assertEquals(10_300L, world.balance(ben));
        assertEquals(1_700L, world.funds(id));
        assertEquals(300L, world.get(id).total().wages());
        world.now += DAY;
        companies().online(List.of(ben), 1_800, OFF, world.now);
        assertEquals(10_300L, world.balance(ben));
        world.workHalfHour(ben);
        assertEquals(10_600L, world.balance(ben));
    }

    @Test void leavingAndComingBackStartsNoNewDay() {
        UUID id = world.found(ada, "Iron Works", 5_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.hire(id, cy, CompanyRole.WORKER);
        companies().setLimits(id, ada, 10, 100L);
        companies().setWage(id, ada, cy, 300L, RULES);
        world.workHalfHour(cy);
        companies().tookItems(world.get(id), cy, 10, world.now);
        companies().spent(world.get(id), ben, 100L, world.now);
        companies().remove(id, cy, cy);
        companies().remove(id, ben, ben);
        // Also across a save, and an export says what is still kept.
        world.reload();
        assertEquals(10, companies().exportFor(cy).get(0).getAsJsonObject().get("items_taken_that_day").getAsInt());
        assertFalse(companies().exportFor(cy).get(0).getAsJsonObject().has("role"));
        world.hire(id, cy, CompanyRole.WORKER);
        world.hire(id, ben, CompanyRole.MANAGER);
        companies().setWage(id, ada, cy, 300L, RULES);
        world.workHalfHour(cy);
        assertEquals(10_300L, world.balance(cy));
        assertEquals(0L, companies().itemsLeft(world.get(id), cy, world.now));
        assertEquals(0L, companies().creditsLeft(world.get(id), ben, world.now));
        // The next day nothing is left of somebody who stayed away, and an erasure does not wait for it.
        companies().remove(id, cy, cy);
        companies().remove(id, ben, ben);
        erase(ben);
        assertEquals(0, companies().exportFor(ben).size());
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(1, companies().exportFor(cy).size());
        world.now += DAY;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(0, companies().exportFor(cy).size());
    }

    @Test void aManagerDoesNotTouchTheOwnersInvitations() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.hire(id, cy, CompanyRole.WORKER);
        companies().invite(id, ada, dee, CompanyRole.MANAGER, true, RULES, world.now);
        companies().invite(id, ada, cy, CompanyRole.OWNER, false, RULES, world.now);
        assertEquals(CompanyResult.NOT_ALLOWED, companies().withdrawInvite(id, ben, dee));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().withdrawInvite(id, ben, cy));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().invite(id, ben, dee, CompanyRole.WORKER, false, RULES, world.now));
        assertEquals(2, world.get(id).invites().size());
        assertEquals(CompanyResult.OK, companies().withdrawInvite(id, ada, dee));
        assertEquals(CompanyResult.OK, companies().invite(id, ben, dee, CompanyRole.WORKER, false, RULES, world.now));
        assertEquals(CompanyResult.OK, companies().withdrawInvite(id, ben, dee));
        assertEquals(1, world.get(id).invites().size());
    }

    @Test void wagesOwedAreKeptAndPaidBeforeAnythingElse() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.WORKER);
        companies().setWage(id, ada, ben, 1_000L, RULES);
        for (int day = 0; day < 3; day++) {
            world.workHalfHour(ben);
            world.now += DAY;
        }
        Company company = world.get(id);
        assertEquals(0L, world.funds(id));
        assertEquals(1_000L, company.owed(ben));
        // What comes in pays the wage first; a dismissal does not wipe it out.
        companies().remove(id, ada, ben);
        assertEquals(CompanyResult.OK, companies().payIn(id, ada, 400L, RULES));
        assertEquals(600L, company.owed(ben));
        assertEquals(CompanyResult.WAGES_FIRST, companies().shareProfit(id, ada, 1_000L, RULES));
        assertEquals(CompanyResult.OK, companies().payIn(id, ada, 1_600L, RULES));
        assertEquals(0L, company.owed(ben));
        assertEquals(1_000L, world.funds(id));
        assertEquals(13_000L, world.balance(ben));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().payIn(id, ben, 5L, RULES));
    }

    @Test void aProfitShareNeverPaysOutMoreThanThereIs() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        assertEquals(CompanyResult.NOT_ALLOWED, companies().shareProfit(id, ben, 1_000L, RULES));
        assertEquals(CompanyResult.TOO_LITTLE, companies().shareProfit(id, ada, 999L, RULES));
        assertEquals(CompanyResult.NO_CREDITS, companies().shareProfit(id, ada, 4_001L, RULES));
        assertEquals(CompanyResult.NO_CREDITS, companies().shareProfit(id, ada, Long.MAX_VALUE, RULES));
        // One credit a share; the 999 that do not divide stay.
        assertEquals(CompanyResult.OK, companies().shareProfit(id, ada, 1_999L, RULES));
        assertEquals(3_000L, world.funds(id));
        assertEquals(6_000L + 750L, world.balance(ada));
        assertEquals(9_000L + 250L, world.balance(ben));
        // Nobody buys in cheaply once profit has been shared out.
        assertEquals(CompanyResult.FOUNDING_OVER, companies().invite(id, ada, cy, CompanyRole.WORKER, true, RULES, world.now));
    }

    // --- votes and absence ---------------------------------------------------------------

    @Test void afterThirtyDaysTheSharesChooseANewOwner() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.coFound(id, ben, 3_000L);
        world.hire(id, cy, CompanyRole.WORKER);
        assertEquals(CompanyResult.OWNER_NOT_AWAY, companies().callVote(id, ben, ben, RULES, world.now));
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        assertEquals(CompanyResult.NOT_ALLOWED, companies().callVote(id, cy, cy, RULES, world.now));
        assertEquals(CompanyResult.NOT_ALLOWED, companies().callVote(id, ben, dee, RULES, world.now));
        assertEquals(CompanyResult.NO_VOTE, companies().castVote(id, ben, true));
        assertEquals(CompanyResult.OK, companies().callVote(id, ben, ben, RULES, world.now));
        assertEquals(CompanyResult.VOTE_RUNNING, companies().callVote(id, ben, cy, RULES, world.now));
        assertEquals(CompanyResult.NO_SHARES, companies().castVote(id, cy, true));
        assertEquals(CompanyResult.OK, companies().castVote(id, ben, true));
        world.now += CompanyRules.VOTE_DAYS * DAY - 1L;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(ada, world.get(id).owner());
        world.now++;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(ben, world.get(id).owner());
        assertEquals(CompanyRole.MANAGER, world.get(id).role(ada));
        assertFalse(CompanySection.ownerAway(world.get(id), world.now));
    }

    @Test void aVoteGivesNobodyMoreCompaniesThanTheyMayOwn() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.coFound(id, ben, 3_000L);
        world.hire(id, cy, CompanyRole.MANAGER);
        world.found(cy, "Gold Works", 2_000L);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        assertEquals(CompanyResult.OWNS_ENOUGH, companies().callVote(id, ben, cy, RULES, world.now));
        // Nor does a company founded while the vote runs.
        assertEquals(CompanyResult.OK, companies().callVote(id, ben, ben, RULES, world.now));
        companies().castVote(id, ben, true);
        world.found(ben, "Tin Works", 2_000L);
        world.now += CompanyRules.VOTE_DAYS * DAY;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(ada, world.get(id).owner());
    }

    @Test void anOwnerWhoComesBackEndsTheVote() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        companies().callVote(id, ben, ben, RULES, world.now);
        companies().online(List.of(ada), 60, RULES, world.now);
        assertNull(world.get(id).candidate());
        assertEquals(CompanyResult.OWNER_NOT_AWAY, companies().callVote(id, ben, ben, RULES, world.now));
    }

    @Test void aVoteNobodyBacksChangesNothing() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        companies().callVote(id, ben, ben, RULES, world.now);
        world.now += CompanyRules.VOTE_DAYS * DAY;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertEquals(ada, world.get(id).owner());
        assertNull(world.get(id).candidate());
    }

    @Test void afterNinetyDaysWithoutItsOwnerACompanyCloses() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_001L);
        world.now += CompanyRules.CLOSE_AFTER_DAYS * DAY - 1L;
        companies().housekeeping(RULES, world.now, world.windUp());
        assertNotNull(world.get(id));
        world.now++;
        companies().housekeeping(OFF, world.now, world.windUp());
        assertNotNull(world.get(id));
        companies().housekeeping(RULES, world.now, world.windUp());
        assertNull(world.get(id));
        assertTrue(companies().isEmpty());
        // 750 and 250 shares at four credits each; the one left over goes to the largest holder.
        assertEquals(6_000L + 3_001L, world.balance(ada));
        assertEquals(8_999L + 1_000L, world.balance(ben));
    }

    @Test void companiesSwitchedOffForMonthsDoNotCloseWhenTheyComeBack() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.now += 200L * DAY;
        companies().online(List.of(ada), 60, OFF, world.now);
        companies().housekeeping(RULES, world.now, world.windUp());
        assertNotNull(world.get(id));
    }

    @Test void onlyTheOwnerOrAnOperatorCloses() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        assertEquals(CompanyResult.NOT_ALLOWED, companies().close(id, ben, false, world.windUp()));
        EconomyHealth.freeze();
        assertEquals(CompanyResult.FAILED, companies().close(id, ada, false, world.windUp()));
        EconomyHealth.clear();
        assertEquals(2_000L, world.funds(id));
        assertEquals(CompanyResult.OK, companies().close(id, cy, true, world.windUp()));
        assertEquals(9_000L, world.balance(ada));
    }

    // --- erasure, saving, export ---------------------------------------------------------

    private String saved() { return CompanySection.CODEC.encodeStart(JsonOps.INSTANCE, companies()).getOrThrow().toString(); }

    private void erase(UUID player) {
        companies().forgetPlayer(player, world.windUp(), world.now);
        assertFalse(saved().contains(player.toString()));
    }

    @Test void erasingAWorkerLeavesNothingOfThem() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.WORKER);
        world.hire(id, cy, CompanyRole.MANAGER);
        companies().setWage(id, ada, ben, 1_000L, RULES);
        for (int day = 0; day < 3; day++) { world.workHalfHour(ben); world.now += DAY; }
        companies().invite(id, ada, ben, CompanyRole.OWNER, false, RULES, world.now);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        companies().callVote(id, cy, ben, RULES, world.now);
        assertTrue(saved().contains(ben.toString()));
        erase(ben);
        assertNull(world.get(id).candidate());
        assertEquals(0L, world.get(id).owedTotal());
        assertEquals(2, world.get(id).staffCount());
    }

    @Test void erasingACoFounderTakesTheirSharesOutOfTheWorld() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        world.hire(id, cy, CompanyRole.MANAGER);
        companies().callVote(id, ben, cy, RULES, world.now);
        companies().castVote(id, ben, true);
        erase(ben);
        assertEquals(750, world.get(id).totalShares());
        assertEquals(4_000L, world.funds(id));
        // The whole profit still divides over the shares that are left.
        assertEquals(CompanyResult.OK, companies().shareProfit(id, ada, 1_500L, RULES));
        assertEquals(6_000L + 1_500L, world.balance(ada));
    }

    @Test void erasingTheOwnerPassesTheCompanyToTheLargestHolder() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        world.coFound(id, cy, 2_000L);
        companies().remove(id, ada, cy);
        // A smaller invitation still open must not undo it later.
        companies().invite(id, ada, cy, CompanyRole.WORKER, false, RULES, world.now);
        erase(ada);
        assertEquals(cy, world.get(id).owner());
        assertEquals(CompanyResult.NO_INVITE, companies().accept(id, cy, 0L, RULES, world.now));
        assertEquals(cy, world.get(id).owner());
        assertEquals(6_000L, world.funds(id));
    }

    @Test void erasingTheLastHolderClosesTheCompanyForTheReserve() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.hire(id, ben, CompanyRole.WORKER);
        companies().setWage(id, ada, ben, 500L, RULES);
        world.workHalfHour(ben);
        long reserve = world.reserve();
        erase(ada);
        assertNull(world.get(id));
        assertEquals(reserve + 2_500L, world.reserve());
        assertEquals(10_500L, world.balance(ben));
    }

    @Test void anErasureWhileTheEconomyStandsStillLosesNoCredits() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        EconomyHealth.freeze();
        erase(ada);
        companies().housekeeping(RULES, world.now, world.windUp());
        assertNotNull(world.get(id));
        world.reload();
        assertEquals(3_000L, world.funds(id));
        EconomyHealth.clear();
        long reserve = world.reserve();
        companies().housekeeping(RULES, world.now, world.windUp());
        assertNull(world.get(id));
        assertEquals(reserve + 3_000L, world.reserve());
    }

    @Test void everythingSurvivesASave() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        world.hire(id, cy, CompanyRole.WORKER);
        companies().setLogo(id, ada, CompanyLogo.unpack(new CompanyLogo(3, 4, 5).packed()));
        companies().setWage(id, ada, cy, 700L, RULES);
        companies().setLimits(id, ada, 11, 222L);
        world.workHalfHour(cy);
        companies().tookItems(world.get(id), cy, 4, world.now);
        companies().spent(world.get(id), ben, 22L, world.now);
        companies().invite(id, ada, dee, CompanyRole.MANAGER, false, RULES, world.now);
        world.now += CompanyRules.VOTE_AFTER_DAYS * DAY;
        companies().callVote(id, ben, cy, RULES, world.now);
        companies().castVote(id, ben, false);
        String before = saved();
        world.reload();
        assertEquals(before, saved());
        Company company = world.get(id);
        assertEquals(new CompanyLogo(3, 4, 5), company.logo());
        assertEquals(700L, company.wage(cy));
        assertEquals(cy, company.candidate());
        assertEquals(3_300L, world.funds(id));
    }

    @Test void anExportHoldsNobodyElse() {
        UUID id = world.found(ada, "Iron Works", 3_000L);
        world.coFound(id, ben, 1_000L);
        world.hire(id, cy, CompanyRole.WORKER);
        companies().invite(id, ada, dee, CompanyRole.WORKER, false, RULES, world.now);
        for (UUID player : List.of(ada, ben, cy, dee)) {
            JsonArray rows = companies().exportFor(player);
            assertEquals(1, rows.size());
            assertEquals("Iron Works", rows.get(0).getAsJsonObject().get("company").getAsString());
            for (UUID other : List.of(ada, ben, cy, dee)) assertFalse(rows.toString().contains(other.toString()));
        }
        assertEquals("OWNER", companies().exportFor(ada).get(0).getAsJsonObject().get("role").getAsString());
        assertEquals(250, companies().exportFor(ben).get(0).getAsJsonObject().get("shares").getAsInt());
        assertEquals("WORKER", companies().exportFor(dee).get(0).getAsJsonObject().get("invited_as").getAsString());
        assertEquals(0, companies().exportFor(new UUID(1L, 1L)).size());
    }

    @Test void theBooksForgetNothingWhenDaysDropOut() {
        UUID id = world.found(ada, "Iron Works", 4_000L);
        long income = 0L;
        for (int day = 0; day < 40; day++) {
            assertTrue(world.store.execute(za.co.neroland.neroeconomy.economy.LedgerPlan.of(
                    za.co.neroland.neroeconomy.trade.TradeWorld.account(ben), world.get(id).account(), 10L + day,
                    za.co.neroland.neroeconomy.economy.TransactionType.MARKET_PURCHASE)).ok());
            income += 10L + day;
            world.wall += DAY;
            world.now = world.store.ledger().now();
            companies().online(List.of(ada), 60, RULES, world.now);
            companies().housekeeping(RULES, world.now, world.windUp());
        }
        assertTrue(world.get(id).books().size() <= CompanyRules.BOOK_DAYS);
        assertEquals(income, world.get(id).total().income());
    }

    /** What a restaurant, ferry or ride of another mod does: it knows accounts as bare ids. */
    @Test void otherModsMayPayACompanyButNotSpendForIt() {
        UUID id = world.found(ada, "Paid By Others", 2_000L);
        za.co.neroland.neroeconomy.economy.EconomySavedData ledger = world.store.ledger();
        var credits = za.co.neroland.neroeconomy.NeroEconomyCommon.CREDITS;
        long before = world.funds(id);
        long bob = ledger.getBalance(ben, credits);
        assertTrue(ledger.transfer(ben, id, credits, 40L));
        assertEquals(before + 40L, world.funds(id));
        assertEquals(before + 40L, ledger.getBalance(id, credits));
        assertEquals(bob - 40L, ledger.getBalance(ben, credits));
        assertEquals(40L, world.get(id).total().income());
        assertFalse(ledger.transfer(id, ben, credits, 40L));
        assertFalse(ledger.withdraw(id, credits, 40L));
        assertFalse(ledger.deposit(id, credits, 40L));
        UUID closed = za.co.neroland.neroeconomy.api.CompanyAccountId.idFrom(new UUID(5L, 6L));
        assertFalse(ledger.transfer(ben, closed, credits, 40L), "no company has this id");
        assertEquals(bob - 40L, ledger.getBalance(ben, credits));
        assertEquals(before + 40L, world.funds(id));
    }
}
