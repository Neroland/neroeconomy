package za.co.neroland.neroeconomy.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.hub.HubAction.CompanyView;
import za.co.neroland.neroeconomy.hub.HubPages.RowRef;
import za.co.neroland.neroeconomy.hub.HubRouter.Result;
import za.co.neroland.neroeconomy.trade.TradeWorld;

/** The Company tab's intents, what each role may send while the hub acts for a company, and who it acts for. */
class HubCompanyTest {
    private static final UUID COMPANY = new UUID(3L, 1L);
    private static final UUID INVITE = new UUID(3L, 2L);
    private static final UUID STAFF = new UUID(3L, 3L);
    private static final UUID ONLINE = new UUID(3L, 4L);
    private static final UUID INVITED = new UUID(3L, 5L);
    private static final UUID JOB = new UUID(3L, 6L);
    private static final Map<UUID, RowRef> ROWS = Map.of(COMPANY, new RowRef(RowRef.Kind.COMPANY, COMPANY, "", 0),
            INVITE, new RowRef(RowRef.Kind.COMPANY_INVITE, INVITE, "", 0),
            STAFF, new RowRef(RowRef.Kind.COMPANY_STAFF, STAFF, "", 0),
            ONLINE, new RowRef(RowRef.Kind.COMPANY_ONLINE, ONLINE, "", 0),
            INVITED, new RowRef(RowRef.Kind.COMPANY_INVITED, INVITED, "", 0),
            JOB, new RowRef(RowRef.Kind.JOB, JOB, "", 0));

    private final TradeWorld world = new TradeWorld();

    @AfterEach void done() { world.close(); }

    private static HubRouter.Context as(HubTab tab, CompanyRole acting) {
        return new HubRouter.Context(tab, ROWS, false, true, false, false, acting);
    }

    private static HubRouter.Intent intent(HubAction action, UUID row, long a, long b, String text) {
        return new HubRouter.Intent(UUID.randomUUID(), action.tab(), action, row, a, b, text);
    }

    private static Result send(HubAction action, CompanyRole acting, UUID row, long a, long b, String text,
            HubRouterTest.Recorder into) {
        return HubRouter.route(intent(action, row, a, b, text), as(action.tab(), acting), into);
    }

    private static String call(HubAction action, UUID row, long a, long b, String text) {
        HubRouterTest.Recorder recorder = new HubRouterTest.Recorder();
        assertEquals(Result.OK, send(action, null, row, a, b, text, recorder), action.name());
        assertEquals(1, recorder.calls.size());
        return recorder.calls.get(0);
    }

    private static void refused(Result why, HubAction action, UUID row, long a, long b, String text) {
        HubRouterTest.Recorder recorder = new HubRouterTest.Recorder();
        assertEquals(why, send(action, null, row, a, b, text, recorder), action.name());
        assertTrue(recorder.calls.isEmpty());
    }

    @Test void eachCompanyActionReachesItsOwnCall() {
        assertEquals("companyView BOOKS", call(HubAction.COMPANY_VIEW, null, CompanyView.BOOKS.ordinal(), 0, ""));
        assertEquals("companyPick COMPANY", call(HubAction.COMPANY_PICK, COMPANY, 0, 0, ""));
        assertEquals("companyAct true", call(HubAction.COMPANY_ACT, null, 1, 0, ""));
        assertEquals("companyFound Iron Star 5 2000", call(HubAction.COMPANY_FOUND, null, 2000, 5, "Iron Star"));
        assertEquals("companyAccept COMPANY_INVITE 300", call(HubAction.COMPANY_ACCEPT, INVITE, 300, 0, ""));
        assertEquals("companyDecline COMPANY_INVITE", call(HubAction.COMPANY_DECLINE, INVITE, 0, 0, ""));
        assertEquals("companyInvite COMPANY_ONLINE true false",
                call(HubAction.COMPANY_INVITE, ONLINE, HubRouter.ROLE_MANAGER, 0, ""));
        assertEquals("companyInvite Alex false true", call(HubAction.COMPANY_INVITE, null, HubRouter.ROLE_WORKER, 1, "Alex"));
        assertEquals("companyWithdraw COMPANY_INVITED", call(HubAction.COMPANY_WITHDRAW, INVITED, 0, 0, ""));
        assertEquals("companyRole COMPANY_STAFF true", call(HubAction.COMPANY_ROLE, STAFF, HubRouter.ROLE_MANAGER, 0, ""));
        assertEquals("companyHandOver COMPANY_STAFF", call(HubAction.COMPANY_HAND_OVER, STAFF, 0, 0, ""));
        assertEquals("companyWage COMPANY_STAFF 40", call(HubAction.COMPANY_WAGE, STAFF, 40, 0, ""));
        assertEquals("companyRemove COMPANY_STAFF", call(HubAction.COMPANY_REMOVE, STAFF, 0, 0, ""));
        assertEquals("companyLimits 64 500", call(HubAction.COMPANY_LIMITS, null, 64, 500, ""));
        assertEquals("companyRename Iron Sun", call(HubAction.COMPANY_RENAME, null, 0, 0, "Iron Sun"));
        assertEquals("companyLogo 9", call(HubAction.COMPANY_LOGO, null, 9, 0, ""));
        assertEquals("companyPayIn 50", call(HubAction.COMPANY_PAY_IN, null, 50, 0, ""));
        assertEquals("companyShare 60", call(HubAction.COMPANY_SHARE, null, 60, 0, ""));
        assertEquals("companyCallVote COMPANY_STAFF", call(HubAction.COMPANY_CALL_VOTE, STAFF, 0, 0, ""));
        assertEquals("companyVote 17 false", call(HubAction.COMPANY_VOTE, null, 0, 17, ""));
        assertEquals("companyLeave", call(HubAction.COMPANY_LEAVE, null, 0, 0, ""));
        assertEquals("companyClose", call(HubAction.COMPANY_CLOSE, null, 0, 0, ""));
    }

    @Test void badNumbersTextsAndForeignRowsAreRefused() {
        refused(Result.NO_ROW, HubAction.COMPANY_REMOVE, UUID.randomUUID(), 0, 0, "");
        refused(Result.NO_ROW, HubAction.COMPANY_REMOVE, INVITE, 0, 0, "");
        refused(Result.NO_ROW, HubAction.COMPANY_ACCEPT, null, 0, 0, "");
        refused(Result.BAD_TEXT, HubAction.COMPANY_INVITE, null, HubRouter.ROLE_WORKER, 0, " ");
        refused(Result.BAD_TEXT, HubAction.COMPANY_RENAME, null, 0, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_PAY_IN, null, 0, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_PAY_IN, null, -5, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_WAGE, STAFF, -1, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_LOGO, null, HubRouter.MAX_LOGO + 1, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_LIMITS, null, -1, 0, "");
        refused(Result.BAD_NUMBER, HubAction.COMPANY_ROLE, STAFF, 99, 0, "");
    }

    @Test void aFrozenEconomyRefusesWhatMovesCredits() {
        HubRouter.Context frozen = new HubRouter.Context(HubTab.COMPANY, ROWS, true, true, false, false, null);
        for (HubRouter.Intent one : List.of(intent(HubAction.COMPANY_FOUND, null, 2000, 0, "Iron Star"),
                intent(HubAction.COMPANY_ACCEPT, INVITE, 10, 0, ""), intent(HubAction.COMPANY_PAY_IN, null, 10, 0, ""),
                intent(HubAction.COMPANY_SHARE, null, 10, 0, ""), intent(HubAction.COMPANY_CLOSE, null, 0, 0, ""))) {
            HubRouterTest.Recorder recorder = new HubRouterTest.Recorder();
            assertEquals(Result.FROZEN, HubRouter.route(one, frozen, recorder), one.action().name());
            assertTrue(recorder.calls.isEmpty());
        }
    }

    /** Whatever the client sends, an action that needs more than the player's role never reaches its service. */
    @Test void theRoleDecidesWhatAnActingPlayerMaySend() {
        int checked = 0;
        for (HubAction action : HubAction.values()) {
            CompanyPermission needs = action.needs();
            if (needs == null) continue;
            assertTrue(action.tab().acts(), action.name());
            for (CompanyRole role : CompanyRole.values()) {
                HubRouterTest.Recorder recorder = new HubRouterTest.Recorder();
                Result result = send(action, role, JOB, 0, 0, "", recorder);
                if (needs.allows(role)) continue;
                // A row of another kind is refused before the role is looked at; either way nothing happens.
                assertTrue(result == Result.NOT_ALLOWED || result == Result.NO_ROW, action + " " + role + " " + result);
                assertTrue(recorder.calls.isEmpty());
                checked++;
            }
        }
        assertTrue(checked > 10);
        assertEquals(Result.NOT_ALLOWED, send(HubAction.JOB_POST, CompanyRole.WORKER, null, 100, 1,
                "D;minecraft:wheat;64;here", new HubRouterTest.Recorder()));
    }

    @Test void aManagerPostsAStaffJob() {
        HubRouterTest.Recorder recorder = new HubRouterTest.Recorder();
        assertEquals(Result.OK, send(HubAction.JOB_POST, CompanyRole.MANAGER, null, 100, 1,
                "D;minecraft:wheat;64;here", recorder));
        assertEquals(List.of("jobPost D;minecraft:wheat;64;here 100 staff"), recorder.calls);
    }

    /** Names reach a company's own people; no page tells anyone a player's id. */
    /** A company is offered to somebody who works for it, so both of its rows are on their page. */
    @Test void anOfferedCompanyCanBeTakenOver() {
        HubPages.Built built = CompanyPages.build(new CompanyPages.CompanyView(CompanyView.HOME, null, "", "", Map.of(),
                List.of(new CompanyPages.CompanyLine(COMPANY, "Iron Star", 1, 1, 2, false)),
                List.of(new CompanyPages.InviteLine(COMPANY, "Iron Star", 1, 2, false, 1000L)),
                List.of(), List.of(), List.of()), 0);
        List<RowRef.Kind> kinds = new ArrayList<>();
        for (HubPage.Row row : built.page().rows()) {
            RowRef ref = built.refs().get(row.id());
            kinds.add(ref.kind());
            assertEquals(COMPANY.toString(), ref.item());
        }
        assertEquals(List.of(RowRef.Kind.COMPANY_INVITE, RowRef.Kind.COMPANY), kinds);
    }

    @Test void noPageCarriesAPlayersId() {
        UUID player = new UUID(0x1234_5678L, 0x9ABC_DEF0L);
        List<CompanyPages.Person> people = new ArrayList<>();
        for (int index = 0; index < 20; index++) people.add(new CompanyPages.Person(new UUID(player.getMostSignificantBits(),
                player.getLeastSignificantBits() + index), "Alex" + index, 1, 50L, 0, 0L, true, false, false, 0L));
        for (CompanyView view : CompanyView.values()) {
            CompanyPages.CompanyView shown = new CompanyPages.CompanyView(view, COMPANY, "Iron Star", "", Map.of(),
                    List.of(), List.of(), people, people, List.of(new CompanyPages.Day(0L, 90L, 20L, 10L, 5L)));
            for (int page = 0; page < 4; page++) {
                HubPages.Built built = CompanyPages.build(shown, page);
                String sent = built.page().toString();
                for (CompanyPages.Person one : people) {
                    assertFalse(sent.contains(one.player().toString()), view.name());
                    assertFalse(built.refs().containsKey(one.player()), view.name());
                }
                assertEquals(built.page().rows().size(), built.refs().size());
            }
        }
        assertNotEquals(CompanyPages.personId(COMPANY, player), CompanyPages.personId(INVITE, player));
        long[] bars = CompanyPages.bars(List.of(new CompanyPages.Day(0L, 90L, 20L, 10L, 5L),
                new CompanyPages.Day(29L, 7L, 0L, 0L, 0L), new CompanyPages.Day(40L, 1L, 1L, 1L, 1L)));
        assertEquals(60, bars.length);
        assertEquals(90L, bars[58]);
        assertEquals(30L, bars[59]);
        assertEquals(7L, bars[0]);
    }

    private UUID found(UUID owner) {
        var founded = world.store.companies().found(owner, "Iron Star", CompanyLogo.DEFAULT, 2_000L,
                CompanyRules.defaults(), UUID.randomUUID(), world.now());
        assertEquals(CompanyResult.OK, founded.result());
        return founded.company().id();
    }

    private void hire(UUID company, UUID owner, UUID player, CompanyRole role) {
        CompanyRules rules = CompanyRules.defaults();
        assertEquals(CompanyResult.OK, world.store.companies().invite(company, owner, player, role, false, rules, world.now()));
        assertEquals(CompanyResult.OK, world.store.companies().accept(company, player, 0L, rules, world.now()));
    }

    @Test void theHubFallsBackToThePlayer() {
        UUID owner = world.player(1, 10_000L), worker = world.player(2, 0L), stranger = world.player(3, 0L);
        UUID company = found(owner);
        hire(company, owner, worker, CompanyRole.WORKER);
        assertEquals(company, HubActor.valid(world.store, true, company, owner));
        assertEquals(company, HubActor.valid(world.store, true, company, worker));
        assertEquals(stranger, HubActor.valid(world.store, true, company, stranger));
        assertEquals(stranger, HubActor.valid(world.store, true, owner, stranger), "another player's account");
        assertEquals(owner, HubActor.valid(world.store, false, company, owner), "companies are off");
        assertEquals(owner, HubActor.valid(world.store, true, null, owner));
        assertEquals(CompanyResult.OK, world.store.companies().remove(company, owner, worker));
        assertEquals(worker, HubActor.valid(world.store, true, company, worker), "the player has left");
    }

    @Test void aManagerNeverCommitsMoreThanTheLimitOrTheWagesOwed() {
        UUID owner = world.player(1, 10_000L), manager = world.player(2, 0L), worker = world.player(3, 0L);
        UUID id = found(owner);
        hire(id, owner, manager, CompanyRole.MANAGER);
        hire(id, owner, worker, CompanyRole.WORKER);
        Company company = world.store.companies().get(id);
        long now = world.now();
        long left = world.store.companies().creditsLeft(company, manager, now);
        assertTrue(left > 0L && left <= world.store.companies().free(company));
        world.store.companies().spent(company, manager, left, now);
        assertEquals(company.managerCredits() - left, world.store.companies().dailyCreditsLeft(company, manager, now));
        assertEquals(0L, world.store.companies().creditsLeft(company, worker, now));
        long items = world.store.companies().itemsLeft(company, worker, now);
        world.store.companies().tookItems(company, worker, 10, now);
        assertEquals(items - 10L, world.store.companies().itemsLeft(company, worker, now));
        world.store.companies().putBackItems(company, worker, 4, now);
        assertEquals(items - 6L, world.store.companies().itemsLeft(company, worker, now));
        assertEquals(Long.MAX_VALUE, world.store.companies().itemsLeft(company, manager, now));
    }

    @Test void aCostNeverWrapsRound() {
        assertEquals(205L, HubActor.cost(10L, 20L, 5L));
        assertEquals(Long.MAX_VALUE, HubActor.cost(Long.MAX_VALUE, 2L, 0L));
        assertEquals(Long.MAX_VALUE, HubActor.cost(1L, Long.MAX_VALUE, 1L));
    }

    @Test void aPageOutOfReachFallsBack() {
        for (CompanyView view : CompanyView.values()) {
            assertEquals(CompanyView.HOME, HubCompany.reachable(view, false, true, true, CompanyRole.OWNER, false, false));
            assertEquals(view == CompanyView.FOUND ? view : CompanyView.HOME,
                    HubCompany.reachable(view, true, true, false, null, false, false));
            assertEquals(view, HubCompany.reachable(view, true, true, true, CompanyRole.OWNER, false, false));
        }
        assertEquals(CompanyView.HOME, HubCompany.reachable(CompanyView.FOUND, true, false, true, CompanyRole.OWNER, false, false));
        assertEquals(CompanyView.OVERVIEW, HubCompany.reachable(CompanyView.MANAGE, true, true, true, CompanyRole.MANAGER, false, false));
        assertEquals(CompanyView.INVITE, HubCompany.reachable(CompanyView.INVITE, true, true, true, CompanyRole.MANAGER, false, false));
        assertEquals(CompanyView.OVERVIEW, HubCompany.reachable(CompanyView.INVITE, true, true, true, CompanyRole.WORKER, false, false));
        // A shareholder who no longer works there sees the totals, never the staff.
        assertEquals(CompanyView.OVERVIEW, HubCompany.reachable(CompanyView.STAFF, true, true, true, null, false, false));
        assertEquals(CompanyView.BOOKS, HubCompany.reachable(CompanyView.BOOKS, true, true, true, null, false, false));
        assertFalse(CompanyPermission.VIEW.allows(null));
    }

    @Test void whoOnlyHoldsSharesOfAListedCompanyDoesNotSeeItsBooks() {
        assertEquals(CompanyView.OVERVIEW, HubCompany.reachable(CompanyView.BOOKS, true, true, true, null, true, false));
        assertEquals(CompanyView.OVERVIEW, HubCompany.reachable(CompanyView.SHARES, true, true, true, null, true, false));
        assertEquals(CompanyView.BOOKS,
                HubCompany.reachable(CompanyView.BOOKS, true, true, true, CompanyRole.WORKER, true, false));
    }

    @Test void theOrdersOfTheCompanyStayWithinReachWhileCompaniesAreOff() {
        for (CompanyView view : CompanyView.values()) assertEquals(CompanyView.SHARES,
                HubCompany.reachable(view, false, true, true, CompanyRole.OWNER, true, true));
    }
}
