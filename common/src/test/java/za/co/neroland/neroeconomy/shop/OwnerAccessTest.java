package za.co.neroland.neroeconomy.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.rules.RuleSide;
import za.co.neroland.neroeconomy.trade.TradeWorld;
import za.co.neroland.neroeconomy.trader.AutoTraderSection;
import za.co.neroland.neroeconomy.trader.FakeSlots;
import za.co.neroland.neroeconomy.trader.TraderRules;

/** Who may use a Player Shop or an Auto-Trader that belongs to a company, and how one changes hands. */
class OwnerAccessTest {
    private static final CompanyRules RULES = CompanyRules.defaults();
    private static final String SHOP = "minecraft:overworld|3";
    private static final String TRADER = "minecraft:overworld|4";
    private static final int WORKER = OwnerAccess.STOCK | OwnerAccess.COMPANY;
    private static final int MANAGER = WORKER | OwnerAccess.MANAGE | OwnerAccess.RULES;
    private static final int OWNER = MANAGER | OwnerAccess.TAKE_BACK;

    private final TradeWorld world = new TradeWorld();
    private final Map<String, FakeSlots> blocks = new HashMap<>();
    private final long now = 1_800_000_000_000L;
    private final UUID ada = world.player(1, 20_000L);
    private final UUID ben = world.player(2, 20_000L);
    private final UUID cy = world.player(3, 20_000L);
    private final UUID dee = world.player(4, 20_000L);
    private final Company company;

    OwnerAccessTest() {
        world.env = world.env.withBinder(TraderRules.binder(blocks::get));
        company = world.store.companies().found(ada, "Iron Works", CompanyLogo.DEFAULT, 5_000L, RULES, new UUID(1L, 1L), now)
                .company();
        hire(ben, CompanyRole.MANAGER);
        hire(cy, CompanyRole.WORKER);
    }

    @AfterEach void done() {
        assertTrue(world.invariants());
        world.close();
    }

    private void hire(UUID player, CompanyRole role) {
        world.store.companies().invite(company.id(), ada, player, role, false, RULES, now);
        assertEquals(CompanyResult.OK, world.store.companies().accept(company.id(), player, 0L, RULES, now));
    }

    private int flags(UUID owner, UUID player) { return OwnerAccess.flags(world.store, true, owner, player); }

    @Test void aPersonsBlockAnswersToThemAlone() {
        assertEquals(OwnerAccess.STOCK | OwnerAccess.MANAGE | OwnerAccess.RULES, flags(ada, ada));
        assertEquals(0, flags(ada, ben));
        assertEquals(0, flags(null, ben));
        // Also with companies switched off.
        assertTrue(OwnerAccess.may(world.store, false, ada, ada, CompanyPermission.OWN));
        assertEquals("", OwnerAccess.companyName(world.store, ada));
    }

    @Test void aCompanysBlockAnswersToTheRoleOfTheMoment() {
        UUID id = company.id();
        assertEquals(OWNER, flags(id, ada));
        assertEquals(MANAGER, flags(id, ben));
        assertEquals(WORKER, flags(id, cy));
        assertEquals(OwnerAccess.COMPANY, flags(id, dee));
        assertEquals("Iron Works", OwnerAccess.companyName(world.store, id));
        world.store.companies().rename(id, ada, false, "Steel Works", RULES);
        assertEquals("Steel Works", OwnerAccess.companyName(world.store, id));
        world.store.companies().setRole(id, ada, ben, CompanyRole.WORKER);
        assertEquals(WORKER, flags(id, ben));
        world.store.companies().remove(id, ada, cy);
        assertEquals(OwnerAccess.COMPANY, flags(id, cy));
        assertFalse(OwnerAccess.may(world.store, false, id, ada, CompanyPermission.STOCK));
        world.store.companies().close(id, ada, false, (one, heir) -> { });
        assertEquals(OwnerAccess.COMPANY, flags(id, ada));
        assertEquals("", OwnerAccess.companyName(world.store, id));
    }

    @Test void onlySomebodyWhoRunsShopsIsOfferedTheCompany() {
        assertEquals(List.of(company), OwnerAccess.targets(world.store, true, ben, ben));
        assertEquals(List.of(), OwnerAccess.targets(world.store, true, cy, cy));
        assertEquals(List.of(), OwnerAccess.targets(world.store, false, ben, ben));
        assertEquals(List.of(), OwnerAccess.targets(world.store, true, ada, ben));
    }

    @Test void aShopGoesToTheCompanyAndBackToItsOwner() {
        world.store.shopOwners().claimKey(SHOP, ben);
        UUID id = company.id();
        assertEquals(CompanyResult.DISABLED, HandOver.shop(world.store, false, SHOP, ben, id));
        assertEquals(CompanyResult.NOT_ALLOWED, HandOver.shop(world.store, true, SHOP, ada, id));
        assertEquals(CompanyResult.NO_COMPANY, HandOver.shop(world.store, true, SHOP, ben, dee));
        assertEquals(CompanyResult.NO_COMPANY,
                HandOver.shop(world.store, true, SHOP, ben, CompanyAccountId.idFrom(new UUID(8L, 8L))));
        assertEquals(CompanyResult.OK, HandOver.shop(world.store, true, SHOP, ben, id));
        assertEquals(id, world.store.shopOwners().owner(SHOP));
        // The one who gave it cannot take it back, and nobody can give it to a third person.
        assertEquals(CompanyResult.NOT_ALLOWED, HandOver.shop(world.store, true, SHOP, ben, ben));
        assertEquals(CompanyResult.NOT_ALLOWED, HandOver.shop(world.store, true, SHOP, ada, dee));
        assertEquals(CompanyResult.OK, HandOver.shop(world.store, true, SHOP, ada, ada));
        assertEquals(ada, world.store.shopOwners().owner(SHOP));
        assertEquals(CompanyResult.FAILED, HandOver.shop(world.store, true, "minecraft:overworld|99", ada, id));
        // A worker gives no shop of theirs away in the company's name.
        world.store.shopOwners().claimKey("minecraft:overworld|5", cy);
        assertEquals(CompanyResult.NOT_ALLOWED, HandOver.shop(world.store, true, "minecraft:overworld|5", cy, id));
    }

    @Test void anAutoTradersRuleEndsWhenItChangesHands() {
        FakeSlots slots = new FakeSlots().input(0, TradeWorld.DIAMOND, 40);
        blocks.put(TRADER, slots);
        world.store.autoTraders().claim(TRADER, ben);
        assertTrue(TraderRules.apply(world.store, world.env, TradeWorld.account(ben), TRADER, RuleSide.BUY, false,
                TradeWorld.GOLD, 5L, 10, 700L).ok());
        assertEquals(19_300L, world.balance(ben));
        assertEquals(CompanyResult.OK, HandOver.trader(world.store, true, world.env, TRADER, ben, company.id()));
        assertEquals(20_000L, world.balance(ben));
        assertEquals(0L, world.escrow());
        assertEquals(40L, slots.inputs(TradeWorld.DIAMOND));
        // From here on the company pays, not the manager.
        assertTrue(TraderRules.apply(world.store, world.env, company.account(), TRADER, RuleSide.BUY, false,
                TradeWorld.GOLD, 5L, 10, 700L).ok());
        assertEquals(4_300L, world.store.companies().balance(company));
        assertEquals(20_000L, world.balance(ben));
        assertEquals(CompanyResult.OK, HandOver.trader(world.store, true, world.env, TRADER, ada, ada));
        assertEquals(5_000L, world.store.companies().balance(company));
        assertEquals(ada, world.store.autoTraders().owner(TRADER));
        assertEquals(0, world.store.rules().size());
    }

    @Test void anAutoTradersListedGoodsComeBackToItsSlotsOnce() {
        FakeSlots slots = new FakeSlots().input(0, TradeWorld.DIAMOND, 40);
        blocks.put(TRADER, slots);
        world.store.autoTraders().claim(TRADER, ben);
        assertTrue(TraderRules.apply(world.store, world.env, TradeWorld.account(ben), TRADER, RuleSide.SELL, false,
                TradeWorld.DIAMOND, 50L, 30, 30L).ok());
        for (int tick = 1; tick < 20 && world.store.rules().hasWork(); tick++) world.store.rules().evaluatePending(world.env, tick);
        long listed = world.inStore(TradeWorld.DIAMOND, Lot.PRISTINE);
        assertTrue(listed > 0L);
        assertEquals(40L, listed + slots.inputs(TradeWorld.DIAMOND));
        assertEquals(CompanyResult.OK, HandOver.trader(world.store, true, world.env, TRADER, ben, company.id()));
        assertEquals(40L, world.inStore(TradeWorld.DIAMOND, Lot.PRISTINE) + slots.inputs(TradeWorld.DIAMOND));
        assertEquals(0, world.store.book().size());
    }

    @Test void aCompanyHasNoMoreAutoTradersThanAPerson() {
        for (int i = 0; i < AutoTraderSection.MAX_PER_OWNER; i++)
            assertTrue(world.store.autoTraders().claim("minecraft:the_end|" + i, company.id()));
        world.store.autoTraders().claim(TRADER, ada);
        assertEquals(CompanyResult.TOO_MUCH, HandOver.trader(world.store, true, world.env, TRADER, ada, company.id()));
        assertEquals(ada, world.store.autoTraders().owner(TRADER));
    }

    @Test void aManagerSpendsUpToTheDaysLimitAndNeverTheWages() {
        UUID id = company.id();
        world.store.companies().setLimits(id, ada, 64, 1_000L);
        assertEquals(CompanyResult.OK, OwnerAccess.maySpend(world.store, id, ben, 1_000L, 0L, now));
        assertEquals(CompanyResult.DAILY_LIMIT, OwnerAccess.maySpend(world.store, id, ben, 1_001L, 0L, now));
        assertEquals(CompanyResult.OK, OwnerAccess.maySpend(world.store, id, ada, 5_000L, 0L, now));
        assertEquals(CompanyResult.NO_CREDITS, OwnerAccess.maySpend(world.store, id, ada, 5_001L, 0L, now));
        assertEquals(CompanyResult.OK, OwnerAccess.maySpend(world.store, id, ada, 5_001L, 1L, now));
        assertEquals(CompanyResult.NOT_ALLOWED, OwnerAccess.maySpend(world.store, id, cy, 1L, 0L, now));
        world.store.companies().spent(company, ben, 600L, now);
        assertEquals(CompanyResult.DAILY_LIMIT, OwnerAccess.maySpend(world.store, id, ben, 401L, 0L, now));
        assertEquals(CompanyResult.OK, OwnerAccess.maySpend(world.store, ada, ada, Long.MAX_VALUE, 0L, now));
    }
}
