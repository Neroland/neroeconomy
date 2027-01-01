package za.co.neroland.neroeconomy.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.company.shares.ShareRules;
import za.co.neroland.neroeconomy.trade.TradeWorld;

/** What the companies section shows to whom. */
class CompanyLinkTest extends TradeWorld {
    private static final long NOW = 1_800_000_000_000L;
    private static final CompanyRules RULES = CompanyRules.defaults();

    private CompanyLink.View view(UUID who) {
        return CompanyLink.read(store.companies(), store.shareMarket(), who, NOW, NOW);
    }

    @Test void everybodySeesOnlyWhatIsTheirs() {
        UUID ada = player(1, 100_000L);
        UUID ben = player(2, 100_000L);
        UUID cleo = player(3, 100_000L);
        store.shareMarket().setRules(() -> new ShareRules(true, 0, 0L, 0, 20, 1_000L));
        UUID id = store.companies().found(ada, "Iron Works", new CompanyLogo(3, 4, 5), 6_000L, RULES,
                new UUID(1L, 2L), NOW).company().id();
        store.companies().invite(id, ada, ben, CompanyRole.WORKER, false, RULES, NOW);
        assertEquals(1, view(ben).invites());
        store.companies().accept(id, ben, 0L, RULES, NOW);
        store.companies().setWage(id, ada, ben, 100L, RULES);

        CompanyLink.Row worker = view(ben).companies().get(0);
        assertEquals("worker", worker.role());
        assertEquals(100L, worker.inside().wage());
        assertEquals(6_000L, worker.inside().balance());
        assertNull(worker.market());
        assertTrue(view(cleo).companies().isEmpty());

        store.shareMarket().list(id, ada, 200, 100L, NOW);
        store.shareMarket().placeBuy(id, cleo, 50, 100L, NOW);
        CompanyLink.Row investor = view(cleo).companies().get(0);
        assertEquals("investor", investor.role());
        assertEquals(50, investor.shares());
        assertNull(investor.inside());
        assertNotNull(investor.market());
        assertEquals(150L, investor.market().forSale());
        assertEquals("owner", view(ada).companies().get(0).role());
        assertEquals(investor.handle(), worker.handle());

        for (UUID who : new UUID[] {ada, ben, cleo}) {
            String sent = CompanyLink.json(view(who)).toString();
            assertFalse(sent.contains("Iron Works"), sent);
            for (UUID secret : new UUID[] {ada, ben, cleo, id}) assertFalse(sent.contains(secret.toString()), sent);
        }
        close();
    }
}
