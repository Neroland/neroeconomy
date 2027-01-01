package za.co.neroland.neroeconomy.obligation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.economy.StoreTesting;
import za.co.neroland.neroeconomy.trade.TradeWorld;

/** A company's jobs for its own staff: who sees them, and how they are saved. */
class StaffJobTest {
    private final TradeWorld world = new TradeWorld();
    private final CompanyRules rules = CompanyRules.defaults();

    @AfterEach void done() { world.close(); }

    /** Puts a job up without a server: posting one reads live settings and the item registry. */
    @SuppressWarnings("unchecked")
    private EconomyJob post(UUID issuer, boolean staffOnly) {
        EconomyJob job = new EconomyJob(UUID.randomUUID(), JobType.CONTRACT, issuer, "", TradeWorld.IRON, 16, "", 100L,
                world.now() + TradeWorld.DAY, JobState.OPEN, 0L, staffOnly);
        try {
            Field jobs = ObligationSavedData.class.getDeclaredField("jobs");
            jobs.setAccessible(true);
            ((Map<UUID, EconomyJob>) jobs.get(world.store.obligations())).put(job.id(), job);
        } catch (ReflectiveOperationException broken) {
            throw new AssertionError(broken);
        }
        return job;
    }

    @Test void onlyStaffSeeAndClaimAStaffJob() {
        UUID owner = world.player(1, 10_000L), worker = world.player(2, 0L), stranger = world.player(3, 0L);
        var founded = world.store.companies().found(owner, "Iron Star", CompanyLogo.DEFAULT, 2_000L, rules,
                UUID.randomUUID(), world.now());
        assertEquals(CompanyResult.OK, founded.result());
        UUID company = founded.company().id();
        assertEquals(CompanyResult.OK, world.store.companies().invite(company, owner, worker, CompanyRole.WORKER, false,
                rules, world.now()));
        assertEquals(CompanyResult.OK, world.store.companies().accept(company, worker, 0L, rules, world.now()));
        EconomyJob staff = post(company, true);
        EconomyJob open = post(company, false);
        ObligationSavedData jobs = world.store.obligations();
        assertEquals(2, jobs.jobsFor(worker, null).size());
        assertEquals(2, jobs.jobsFor(owner, null).size());
        assertEquals(List.of(open.id()), jobs.jobsFor(stranger, null).stream().map(EconomyJob::id).toList());
        assertEquals(List.of(open.id()), jobs.jobsFor(null, null).stream().map(EconomyJob::id).toList());
        assertFalse(jobs.claim(staff.id(), stranger, world.now()));
        assertTrue(jobs.claim(staff.id(), worker, world.now()));

        world.reload();
        jobs = world.store.obligations();
        assertEquals(1, jobs.jobsFor(stranger, null).size());
        assertEquals(2, jobs.jobsFor(worker, null).size());
        // Whoever leaves the company no longer sees its staff jobs.
        assertEquals(CompanyResult.OK, world.store.companies().remove(company, owner, worker));
        assertEquals(1, jobs.jobsFor(worker, null).size());
    }

    @Test void aJobSavedBeforeStaffJobsIsForEveryone() {
        EconomyJob staff = post(new UUID(9L, 9L), true);
        JsonElement saved = StoreTesting.encode(world.store);
        assertTrue(StoreTesting.decode(saved).obligations().jobs(null).get(0).staffOnly());
        strip(saved);
        EconomyJob old = StoreTesting.decode(saved).obligations().jobs(null).get(0);
        assertEquals(staff.id(), old.id());
        assertFalse(old.staffOnly());
    }

    private static void strip(JsonElement in) {
        if (in.isJsonArray()) in.getAsJsonArray().forEach(StaffJobTest::strip);
        if (!in.isJsonObject()) return;
        JsonObject object = in.getAsJsonObject();
        if (object.has("payout")) object.remove("staff");
        object.entrySet().forEach(entry -> strip(entry.getValue()));
    }
}
