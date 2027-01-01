package za.co.neroland.neroeconomy.company;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ShareSplitTest {
    private static Map<UUID, Long> paid(long... amounts) {
        Map<UUID, Long> out = new LinkedHashMap<>();
        for (int i = 0; i < amounts.length; i++) out.put(new UUID(0L, i), amounts[i]);
        return out;
    }

    private static List<Integer> split(long... amounts) { return List.copyOf(ShareSplit.split(paid(amounts), 1_000).values()); }

    @Test void sharesFollowTheMoney() {
        assertEquals(List.of(1_000), split(1L));
        assertEquals(List.of(500, 500), split(2_000L, 2_000L));
        assertEquals(List.of(750, 250), split(3_000L, 1_000L));
        // A third each: the one left over goes to whoever paid first.
        assertEquals(List.of(334, 333, 333), split(700L, 700L, 700L));
        // Too little for a whole share still gets one.
        assertEquals(List.of(999, 1), split(1_000_000_000_000L, 1L));
        assertEquals(List.of(), split(0L));
    }

    @Test void thePartsAlwaysAddUp() {
        Random random = new Random(9L);
        for (int run = 0; run < 2_000; run++) {
            long[] amounts = new long[1 + random.nextInt(16)];
            for (int i = 0; i < amounts.length; i++) amounts[i] = 1L + (random.nextLong() >>> (8 + random.nextInt(55)));
            Map<UUID, Integer> parts = ShareSplit.split(paid(amounts), 1_000);
            assertEquals(amounts.length, parts.size());
            assertEquals(1_000, parts.values().stream().mapToInt(Integer::intValue).sum());
            assertTrue(parts.values().stream().allMatch(part -> part >= 1));
        }
    }
}
