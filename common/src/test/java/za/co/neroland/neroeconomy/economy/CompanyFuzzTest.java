package za.co.neroland.neroeconomy.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;

/** Companies in the middle of everything else the store does: no credit and no item is lost or made. */
class CompanyFuzzTest {
    private static final int RUN = 12_000;

    @AfterEach void realClockAgain() { StoreTesting.wallClock(null); }

    private static String saved(FuzzWorld world) {
        return CompanySection.CODEC.encodeStart(JsonOps.INSTANCE, world.store.companies()).getOrThrow().toString()
                + ShareMarket.CODEC.encodeStart(JsonOps.INSTANCE, world.store.shareMarket()).getOrThrow();
    }

    @Test void companiesHoldEveryInvariantAndSurviveACrash() {
        Random picker = new Random(7L);
        Set<Integer> points = new HashSet<>();
        while (points.size() < 20) points.add(picker.nextInt(RUN));
        OperationFuzzer.Result uninterrupted = OperationFuzzer.run(5L, RUN, points, false, CompanyOperations.all());
        OperationFuzzer.Result crashed = OperationFuzzer.run(5L, RUN, points, true, CompanyOperations.all());
        assertEquals(uninterrupted.effects(), crashed.effects());
        assertEquals(uninterrupted.world().fingerprint(), crashed.world().fingerprint());
        assertEquals(saved(uninterrupted.world()), saved(crashed.world()));
        for (FuzzOperation operation : CompanyOperations.all())
            assertTrue(uninterrupted.effects().get(operation.name()) > 0, operation.name() + " never did anything");
    }

    @Test void otherSeedsHoldEveryInvariant() {
        for (long seed = 21L; seed < 25L; seed++)
            OperationFuzzer.run(seed, RUN, Set.of(), false, CompanyOperations.all());
    }
}
