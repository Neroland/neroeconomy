package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.nerolandcore.economy.Business;
import za.co.neroland.nerolandcore.economy.BusinessProvider;
import za.co.neroland.neroeconomy.sibling.MilestoneSection.Milestone;

/** What other mods and the quest pack get to know about companies. */
class CompanyNetworkTest {
    private final ListedWorld world = new ListedWorld();
    private final UUID ada = world.ada;
    private final UUID ben = world.ben;
    private final UUID cleo = world.cleo;
    private final UUID id = world.id;
    private boolean open = true;
    private final BusinessProvider shops = new CompanyBusinesses(world::companies, () -> open);

    @AfterEach void done() { world.done(); }

    private boolean has(UUID who, Milestone what) { return world.store.milestones().earned(who, what); }

    @Test void otherModsSeeAnAccountAndAName() {
        Business company = new Business(id, world.company().name());
        assertEquals(List.of(company), shops.of(ada));
        assertEquals(List.of(), shops.of(world.dora));
        assertEquals(Optional.of(company), shops.find(id));
        assertEquals(Optional.empty(), shops.find(ada));
        open = false;
        assertEquals(List.of(), shops.of(ada));
        assertEquals(Optional.empty(), shops.find(id));
    }

    @Test void milestonesGoToThePlayerTheyAreAbout() {
        assertTrue(has(ada, Milestone.COMPANY_FOUNDED));
        assertFalse(has(ben, Milestone.COMPANY_FOUNDED));
        assertFalse(has(ada, Milestone.COMPANY_LISTED));
        world.list(200);
        assertTrue(has(ada, Milestone.COMPANY_LISTED));
        assertFalse(has(ben, Milestone.COMPANY_LISTED));
        assertFalse(has(cleo, Milestone.COMPANY_SHARES));
        world.buy(cleo, 100, 100L);
        assertTrue(has(cleo, Milestone.COMPANY_SHARES));
        assertFalse(has(ada, Milestone.COMPANY_SHARES));
    }

    @Test void wagesAndProfitCountOnlyOncePaid() {
        world.ok(world.companies().setWage(id, ada, ben, 100L, CompanyWorld.RULES));
        assertFalse(has(ben, Milestone.COMPANY_WAGE));
        world.workHalfHour(ben);
        assertTrue(has(ben, Milestone.COMPANY_WAGE));
        assertFalse(has(ada, Milestone.COMPANY_WAGE));
        assertFalse(has(ben, Milestone.COMPANY_PROFIT));
    }
}
