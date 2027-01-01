package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static za.co.neroland.neroeconomy.company.CompanyWorld.DIAMOND;
import static za.co.neroland.neroeconomy.company.CompanyWorld.IRON;
import static za.co.neroland.neroeconomy.company.CompanyWorld.RULES;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.SystemAccountId;
import za.co.neroland.neroeconomy.book.BookResult;
import za.co.neroland.neroeconomy.book.OrderSource;
import za.co.neroland.neroeconomy.book.Placed;
import za.co.neroland.neroeconomy.book.VaultGoods;
import za.co.neroland.neroeconomy.economy.LedgerPlan;
import za.co.neroland.neroeconomy.economy.TransactionType;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.market.CancelResult;
import za.co.neroland.neroeconomy.obligation.EconomyJob;
import za.co.neroland.neroeconomy.obligation.JobState;
import za.co.neroland.neroeconomy.obligation.JobType;
import za.co.neroland.neroeconomy.obligation.ObligationSavedData;

/** What a listed company may pay for goods and to its founders. Diamonds are worth 10 credits here, iron has no price. */
class ListedSpendingTest {
    private final ListedWorld world = new ListedWorld();
    private final UUID ada = world.ada;
    private final UUID ben = world.ben;
    private final UUID cleo = world.cleo;
    private final UUID id = world.id;
    private final AccountId account = world.company().account();

    @BeforeEach void prices() {
        world.market().spending().setPrices(item -> item.equals(DIAMOND) ? 10_000L : -1L);
    }

    @AfterEach void done() { world.done(); }

    private Placed buy(AccountId who, String item, int count, long price) {
        Placed placed = world.store.book().placeBuy(world.env, who, item, count, price, OrderSource.VAULT, false,
                VaultGoods.receiver(world.store, world.env, who), null);
        world.sound();
        return placed;
    }

    private Placed offer(UUID who, Lot lot, long price) {
        world.stock(who, lot);
        AccountId seller = CompanyWorld.account(who);
        Placed placed = world.store.book().placeSell(world.env, seller, lot, price, OrderSource.VAULT,
                VaultGoods.origin(world.store, world.env, seller), null);
        assertTrue(placed.ok());
        return placed;
    }

    // --- goods -------------------------------------------------------------------------------

    @Test void pricedGoodsCostAtMostOneAndAHalfTimesTheirPrice() {
        assertTrue(buy(account, DIAMOND, 1, 90L).ok(), "not listed yet");
        world.listEmpty();
        long funds = world.funds(id);
        assertEquals(BookResult.COMPANY_PRICE, buy(account, DIAMOND, 1, 16L).result());
        assertEquals(funds, world.funds(id));
        assertTrue(buy(account, DIAMOND, 64, 15L).ok());
        assertTrue(buy(CompanyWorld.account(cleo), DIAMOND, 1, 500L).ok(), "players pay what they like");
    }

    @Test void theSamePriceLimitHoldsForAnOfferOnTheBook() {
        world.listEmpty();
        Placed dear = offer(cleo, new Lot(DIAMOND, 5, Lot.PRISTINE), 16L);
        long funds = world.funds(id);
        assertEquals(BookResult.COMPANY_PRICE, world.store.book().buyFrom(world.env, account, dear.orderId(), 5, 20L,
                VaultGoods.receiver(world.store, world.env, account)).result());
        assertEquals(funds, world.funds(id));
        assertEquals(0L, world.store.vault().total(account, DIAMOND, Lot.PRISTINE));
    }

    @Test void goodsWithoutAPriceShareOneDailyLimit() {
        world.listEmpty();
        Placed first = buy(account, IRON, 60, 10L);
        assertTrue(first.ok());
        assertEquals(BookResult.COMPANY_LIMIT, buy(account, CompanyWorld.GOLD, 41, 10L).result());
        Placed second = buy(account, CompanyWorld.GOLD, 40, 10L);
        assertTrue(second.ok());
        assertEquals(BookResult.COMPANY_LIMIT, buy(account, IRON, 1, 1L).result());
        // What an order that is cancelled has not spent can be spent again.
        assertEquals(CancelResult.CANCELLED, world.store.book().cancel(world.env, second.orderId(), account));
        assertTrue(buy(account, CompanyWorld.GOLD, 40, 10L).ok());
        world.reload();
        prices();
        assertEquals(BookResult.COMPANY_LIMIT, buy(account, IRON, 1, 1L).result());
        world.days(1);
        assertTrue(buy(account, IRON, 1, 1L).ok());
    }

    @Test void theMoneyRulesHoldWhileListingIsOff() {
        world.listEmpty();
        world.rules(ListedWorld.CLOSED);
        assertEquals(BookResult.COMPANY_PRICE, buy(account, DIAMOND, 1, 16L).result());
    }

    // --- founders ----------------------------------------------------------------------------

    @Test void aFounderEarnsNoMoreThanTheDailyLimitInWagesAndJobs() {
        world.listEmpty();
        world.ok(world.companies().setWage(id, ada, ben, 1_000L, RULES));
        bounty(300L);
        assertEquals(1, world.store.obligations().recordKill(world.store.market(), ben, "minecraft:zombie", "", world.now));
        assertEquals(300L, world.claim(ben));
        long before = world.balance(ben);
        world.workHalfHour(ben);
        assertEquals(700L, world.balance(ben) + world.company().owedTotal() - before);
        assertEquals(0L, world.market().spending().founderPayLeft(id, ben, world.now));
        world.sound();
        // A new day, a new limit.
        world.days(1);
        assertEquals(1_000L, world.market().spending().founderPayLeft(id, ben, world.now));
    }

    @Test void aBountyOverTheLimitWaitsForAnotherDay() {
        world.listEmpty();
        bounty(600L);
        assertEquals(1, world.store.obligations().recordKill(world.store.market(), ben, "minecraft:zombie", "", world.now));
        bounty(600L);
        assertEquals(0, world.store.obligations().recordKill(world.store.market(), ben, "minecraft:zombie", "", world.now));
        assertEquals(600L, world.claim(ben));
        world.sound();
        world.days(1);
        assertEquals(1, world.store.obligations().recordKill(world.store.market(), ben, "minecraft:zombie", "", world.now));
        assertEquals(1_200L, world.claim(ben));
        world.sound();
    }

    @Test void aFounderCannotTakeAJobThatPaysMoreThanADayAllows() {
        world.listEmpty();
        UUID big = job(JobType.DELIVERY, IRON, 1_001L);
        assertFalse(world.store.obligations().claim(big, ben, world.now));
        assertTrue(world.store.obligations().claim(big, cleo, world.now), "nobody else has a limit");
        assertTrue(world.store.obligations().claim(job(JobType.DELIVERY, IRON, 1_000L), ben, world.now));
    }

    private UUID bounty(long payout) { return job(JobType.BOUNTY, "minecraft:zombie", payout); }

    private int jobs;

    /** An open job with its payout in escrow. Put in directly: posting one asks the game which items there are. */
    @SuppressWarnings("unchecked")
    private UUID job(JobType type, String target, long payout) {
        assertTrue(world.store.execute(LedgerPlan.of(account, SystemAccountId.ESCROW, payout, TransactionType.MARKET_ESCROW)).ok());
        try {
            Field field = ObligationSavedData.class.getDeclaredField("jobs");
            field.setAccessible(true);
            boolean kill = type == JobType.BOUNTY;
            EconomyJob open = new EconomyJob(new UUID(5L, ++jobs), type, id, "", target, 1,
                    kill ? "" : "minecraft:overworld|0|64|0", payout, world.now() + 30L * CompanyWorld.DAY, JobState.OPEN, 0L,
                    false);
            ((Map<UUID, EconomyJob>) field.get(world.store.obligations())).put(open.id(), open);
            return open.id();
        } catch (ReflectiveOperationException broken) {
            throw new AssertionError(broken);
        }
    }
}
