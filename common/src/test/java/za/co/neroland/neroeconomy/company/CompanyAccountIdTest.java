package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.trade.Accounts;

/** A company's id can be told from a player's wherever only the id is at hand. */
class CompanyAccountIdTest {
    @Test void everyCompanyIdIsKnownForOneAndNoPlayerIdIs() {
        Random random = new Random(4L);
        for (int i = 0; i < 2_000; i++) {
            UUID any = new UUID(random.nextLong(), random.nextLong());
            UUID company = CompanyAccountId.idFrom(any);
            assertTrue(CompanyAccountId.isCompany(company));
            assertEquals(new CompanyAccountId(company), Accounts.of(company));
            assertEquals(company, Accounts.id(Accounts.of(company)));
            UUID offline = UUID.nameUUIDFromBytes(("OfflinePlayer:" + i).getBytes(StandardCharsets.UTF_8));
            UUID online = new UUID(any.getMostSignificantBits() & ~0xF000L | 0x4000L,
                    any.getLeastSignificantBits() >>> 2 | 0x8000000000000000L);
            for (UUID player : new UUID[] {offline, online}) {
                assertFalse(CompanyAccountId.isCompany(player));
                assertEquals(new PlayerAccountId(player), Accounts.of(player));
            }
        }
        assertFalse(CompanyAccountId.isCompany(null));
        assertThrows(IllegalArgumentException.class, () -> new CompanyAccountId(new UUID(1L, 2L)));
    }
}
