package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static za.co.neroland.neroeconomy.company.CompanyWorld.RULES;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.SystemAccountId;
import za.co.neroland.neroeconomy.book.OrderSource;
import za.co.neroland.neroeconomy.book.VaultGoods;
import za.co.neroland.neroeconomy.economy.LedgerPlan;
import za.co.neroland.neroeconomy.economy.TransactionType;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.obligation.EconomyJob;
import za.co.neroland.neroeconomy.obligation.JobState;
import za.co.neroland.neroeconomy.obligation.JobType;
import za.co.neroland.neroeconomy.obligation.ObligationSavedData;
import za.co.neroland.neroeconomy.rules.RuleSide;
import za.co.neroland.neroeconomy.trader.FakeSlots;
import za.co.neroland.neroeconomy.trader.TraderRules;

/** A company that trades, and what becomes of everything it has standing when it ends. */
class CompanyWindUpTest {
    private static final String DIAMOND = CompanyWorld.DIAMOND;
    private static final String IRON = CompanyWorld.IRON;
    private static final String HERE = "minecraft:overworld|1";

    private final CompanyWorld world = new CompanyWorld();
    private final Map<String, FakeSlots> blocks = new HashMap<>();
    private final UUID ada = world.player(1, 20_000L);
    private final UUID ben = world.player(2, 20_000L);

    CompanyWindUpTest() { world.env = world.env.withBinder(TraderRules.binder(blocks::get)); }

    @AfterEach void done() {
        world.done();
    }

    /** A company with goods, orders both ways, a bound rule, a shop and a job. */
    private UUID busy() {
        UUID id = world.found(ada, "Iron Works", 10_000L);
        AccountId account = world.get(id).account();
        world.stockCompany(id, new Lot(DIAMOND, 200, Lot.PRISTINE));
        assertTrue(world.store.book().placeSell(world.env, account, new Lot(DIAMOND, 64, Lot.PRISTINE), 9L, OrderSource.VAULT,
                VaultGoods.origin(world.store, world.env, account), null).ok());
        assertTrue(world.store.book().placeBuy(world.env, account, IRON, 50, 4L, OrderSource.VAULT, false,
                VaultGoods.receiver(world.store, world.env, account), null).ok());
        blocks.put(HERE, new FakeSlots());
        assertTrue(world.store.autoTraders().claim(HERE, id));
        assertTrue(TraderRules.apply(world.store, world.env, account, HERE, RuleSide.BUY, false, CompanyWorld.GOLD, 3L, 10,
                900L).ok());
        job(id, account);
        world.store.shopOwners().claimKey("minecraft:overworld|7", id);
        assertEquals(200L + 900L + 500L, world.escrow());
        assertEquals(10_000L - 1_600L - 2L, world.funds(id));
        return id;
    }

    /** An open job with its payout in escrow. Put in directly: posting one asks the game which items there are. */
    @SuppressWarnings("unchecked")
    private void job(UUID company, AccountId account) {
        assertTrue(world.store.execute(LedgerPlan.of(account, SystemAccountId.ESCROW, 500L, TransactionType.MARKET_ESCROW)).ok());
        try {
            Field jobs = ObligationSavedData.class.getDeclaredField("jobs");
            jobs.setAccessible(true);
            EconomyJob open = new EconomyJob(new UUID(5L, 5L), JobType.DELIVERY, company, "", IRON, 5,
                    "minecraft:overworld|0|64|0", 500L, world.now() + CompanyWorld.DAY, JobState.OPEN, 0L, true);
            ((Map<UUID, EconomyJob>) jobs.get(world.store.obligations())).put(open.id(), open);
        } catch (ReflectiveOperationException broken) {
            throw new AssertionError(broken);
        }
    }

    private void nothingStandsFor(UUID id, AccountId account) {
        assertNull(world.get(id));
        assertEquals(List.of(), world.store.rules().rulesOf(account));
        assertEquals(List.of(), world.store.book().sellsOf(account));
        assertEquals(List.of(), world.store.book().buysOf(account));
        assertEquals(List.of(), world.store.vault().stacks(account));
        assertEquals(List.of(), world.store.obligations().jobsIssuedBy(id));
        assertEquals(List.of(), world.store.autoTraders().locationsOf(id));
        assertEquals(List.of(), world.store.shopOwners().locationsOf(id));
        assertEquals(0L, world.escrow());
        assertEquals(0L, world.ledger().balance(new za.co.neroland.neroeconomy.api.CompanyAccountId(id)));
        assertTrue(world.invariants());
    }

    @Test void aCompanyTradesOnItsOwnAccount() {
        UUID id = world.found(ada, "Iron Works", 5_000L);
        AccountId account = world.get(id).account();
        world.stockCompany(id, new Lot(DIAMOND, 10, Lot.PRISTINE));
        assertTrue(world.store.book().placeSell(world.env, account, new Lot(DIAMOND, 10, Lot.PRISTINE), 100L, OrderSource.VAULT,
                VaultGoods.origin(world.store, world.env, account), null).ok());
        AccountId buyer = CompanyWorld.account(ben);
        assertTrue(world.store.book().placeBuy(world.env, buyer, DIAMOND, 10, 100L, OrderSource.VAULT, false,
                VaultGoods.receiver(world.store, world.env, buyer), null).ok());
        assertEquals(10L, world.held(ben, DIAMOND));
        assertEquals(5_000L - 1L + 1_000L - 20L, world.funds(id));
        // The owner's own account saw nothing of it.
        assertEquals(20_000L - 6_000L, world.balance(ada));
        assertEquals(world.funds(id) - 5_000L, world.get(id).total().income() - world.get(id).total().costs());
    }

    @Test void closingPaysEverythingBackAndHandsTheGoodsOver() {
        UUID id = busy();
        AccountId account = world.get(id).account();
        assertEquals(CompanyResult.OK, world.companies().close(id, ada, false, world.windUp()));
        nothingStandsFor(id, account);
        // All but the founding fee and two listing fees is back with the one who held every share.
        assertEquals(18_998L, world.balance(ada));
        assertEquals(200L, world.held(ada, DIAMOND));
        assertEquals(200L, world.inStore(DIAMOND, Lot.PRISTINE));
        assertEquals(ada, world.store.autoTraders().owner(HERE));
        assertEquals(ada, world.store.shopOwners().owner("minecraft:overworld|7"));
    }

    @Test void whatIsLeftIsDividedToTheCredit() {
        assertEquals(3_333L, CompanySection.part(10_000L, 1L, 3L));
        assertEquals(333L, CompanySection.part(999L, 334L, 1_000L));
        assertEquals(Long.MAX_VALUE, CompanySection.part(Long.MAX_VALUE, 1_000L, 1_000L));
    }

    @Test void aFullVaultOfTheHeirLosesNothing() {
        UUID id = busy();
        for (int i = 0; i < 54; i++) world.stock(ada, new Lot(IRON, 64, Lot.PRISTINE));
        assertEquals(CompanyResult.OK, world.companies().close(id, ada, false, world.windUp()));
        assertEquals(200L, world.held(ada, DIAMOND));
        assertEquals(54L * 64L, world.held(ada, IRON));
    }

    @Test void withNobodyLeftTheReserveIsPaidAndTheBlocksHaveNoOwner() {
        UUID id = busy();
        AccountId account = world.get(id).account();
        long reserve = world.reserve();
        world.companies().forgetPlayer(ada, world.windUp(), world.now);
        nothingStandsFor(id, account);
        assertEquals(reserve + 9_998L, world.reserve());
        assertEquals(0L, world.inStore(DIAMOND, Lot.PRISTINE));
        assertNull(world.store.autoTraders().owner(HERE));
        assertNull(world.store.shopOwners().owner("minecraft:overworld|7"));
    }

    @Test void moneyOwedToACompanyGoesStraightToItsAccount() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        assertTrue(world.store.execute(LedgerPlan.of(CompanyWorld.account(ben),
                SystemAccountId.ESCROW, 300L, TransactionType.MARKET_ESCROW)).ok());
        assertTrue(world.store.market().addCreditClaim(id, 300L, TransactionType.CONTRACT_PAYOUT));
        assertEquals(0L, world.store.market().creditClaimTotal(id));
        assertEquals(2_300L, world.funds(id));
        assertEquals(300L, world.get(id).total().income());
        // More than escrow holds is refused, and nothing moves.
        assertEquals(false, world.store.market().addCreditClaim(id, 1L, TransactionType.CONTRACT_PAYOUT));
        assertEquals(2_300L, world.funds(id));
    }

    @Test void everythingACompanyHasStandingSurvivesASave() {
        UUID id = busy();
        long funds = world.funds(id);
        world.reload();
        assertEquals(funds, world.funds(id));
        assertEquals(136L, world.store.vault().total(world.get(id).account(), DIAMOND, Lot.PRISTINE));
        assertEquals(1, world.store.book().sellsOf(world.get(id).account()).size());
        assertEquals(1, world.store.rules().rulesOf(world.get(id).account()).size());
        assertEquals(CompanyResult.OK, world.companies().close(id, ada, false, world.windUp()));
        assertEquals(18_998L, world.balance(ada));
    }

    @Test void aHiredManagerSeesTheCompanyUntilDismissed() {
        UUID id = world.found(ada, "Iron Works", 2_000L);
        world.hire(id, ben, CompanyRole.MANAGER);
        assertTrue(world.companies().may(id, ben, CompanyPermission.TRADE));
        world.companies().remove(id, ada, ben);
        assertEquals(false, world.companies().may(id, ben, CompanyPermission.VIEW));
        assertEquals(CompanyResult.NOT_ALLOWED, world.companies().payIn(id, ben, 5L, RULES));
    }
}
