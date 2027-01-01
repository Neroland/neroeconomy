package za.co.neroland.neroeconomy.company;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.book.BuyOrder;
import za.co.neroland.neroeconomy.book.SellOrder;
import za.co.neroland.neroeconomy.book.VaultGoods;
import za.co.neroland.neroeconomy.config.EconomyConfig;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.rules.TradeRule;
import za.co.neroland.neroeconomy.simulation.SimContext;
import za.co.neroland.neroeconomy.simulation.SimPipeline;
import za.co.neroland.neroeconomy.simulation.SimStep;
import za.co.neroland.neroeconomy.trade.TradeEnv;
import za.co.neroland.neroeconomy.trade.Trading;

/** The world side of companies: their settings, the clock their wages run on, and winding one up. */
public final class CompanyWork {
    private static final int MINUTE_TICKS = 1_200;
    private static int countdown = MINUTE_TICKS;

    private CompanyWork() { }

    /** Whether companies are switched on at this moment; off, nobody acts for one. */
    public static boolean enabled() { return EconomyConfig.COMPANIES_ENABLED.get(); }

    /** The server's settings as they are now. */
    public static CompanyRules rules() {
        List<String> blocked = new ArrayList<>();
        for (String word : EconomyConfig.COMPANY_BLOCKED_WORDS.get().split(","))
            if (!word.isBlank()) blocked.add(word.trim());
        return new CompanyRules(EconomyConfig.COMPANIES_ENABLED.get(), EconomyConfig.COMPANY_FOUNDING_FEE.get(),
                EconomyConfig.COMPANY_MIN_CAPITAL.get(), EconomyConfig.COMPANIES_PER_OWNER.get(),
                EconomyConfig.COMPANIES_PER_WORKER.get(), EconomyConfig.COMPANY_MAX_STAFF.get(),
                EconomyConfig.COMPANY_WAGE_CAP.get(), List.copyOf(blocked));
    }

    /** Once a minute: whoever is online has worked a minute, and wages owed are paid where there is money. */
    public static void tick(MinecraftServer server) {
        if (--countdown > 0) return;
        countdown = MINUTE_TICKS;
        if (server == null || EconomyHealth.frozen()) return;
        CompanySection companies = EconomyStore.get(server).companies();
        if (companies.isEmpty()) return;
        List<UUID> online = new ArrayList<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) online.add(player.getUUID());
        companies.online(online, MINUTE_TICKS / 20, rules(), NeroEconomyCommon.CURRENCY_PROVIDER.now());
    }

    /** Registers the slow work, once a simulation step. */
    public static void register(SimPipeline pipeline, Function<SimContext, TradeEnv> env) {
        pipeline.register(new SimStep() {
            @Override public String name() { return "companies"; }
            @Override public boolean housekeeping() { return true; }
            @Override public void run(SimContext context, long step) {
                CompanySection companies = context.store().companies();
                if (companies.isEmpty()) return;
                companies.housekeeping(rules(), context.deadlineTime(), windUp(context.store(), env.apply(context)));
            }
        });
    }

    /** Erasure entry point. Runs before the ledger, shops, jobs, trading and vault forget the player. */
    public static void eraseFor(MinecraftServer server, UUID player) {
        if (server == null || player == null) return;
        EconomyStore store = EconomyStore.get(server);
        store.companies().forgetPlayer(player, windUp(store), NeroEconomyCommon.CURRENCY_PROVIDER.now());
        EconomyStore.afterErasure(server, player);
    }

    public static CompanySection.WindUp windUp(EconomyStore store) { return windUp(store, Trading.env(store)); }

    /**
     * Ends everything a company has standing. Budgets and refunds go to its account, so they are part of what
     * is shared out; goods, shops and Auto-Traders go to the heir. Without an heir the goods are destroyed and
     * the blocks are left without an owner, as when a player is erased.
     */
    public static CompanySection.WindUp windUp(EconomyStore store, TradeEnv env) {
        return (company, heir) -> {
            AccountId account = company.account();
            UUID id = company.id;
            for (TradeRule rule : List.copyOf(store.rules().rulesOf(account))) store.rules().delete(env, account, rule.id());
            for (BuyOrder bid : List.copyOf(store.book().buysOf(account))) store.book().cancel(env, bid.id(), account);
            empty(store, env, account, heir);
            for (SellOrder ask : List.copyOf(store.book().sellsOf(account))) {
                store.book().cancel(env, ask.id(), account);
                // Each lot leaves at once, so a full vault never keeps an order on the book.
                empty(store, env, account, heir);
            }
            store.obligations().closeJobsOf(id);
            store.market().transferShops(id, heir);
            store.shopOwners().transfer(id, heir);
            for (String location : store.autoTraders().locationsOf(id))
                if (heir == null || !store.autoTraders().claim(location, heir)) store.autoTraders().remove(location);
            empty(store, env, account, heir);
        };
    }

    /**
     * A company has just gone on the market. Whatever it was still buying was agreed to under no limits, so its buying
     * rules and purchase orders end and the credits come back, and so do jobs it could never pay now.
     */
    public static void afterListing(EconomyStore store, Company company) {
        if (company != null) afterListing(store, Trading.env(store), company);
    }

    static void afterListing(EconomyStore store, TradeEnv env, Company company) {
        AccountId account = company.account();
        for (TradeRule rule : List.copyOf(store.rules().rulesOf(account)))
            if (rule.buys()) store.rules().delete(env, account, rule.id());
        for (BuyOrder bid : List.copyOf(store.book().buysOf(account))) store.book().cancel(env, bid.id(), account);
        store.obligations().closeUnpayableJobsOf(company.id);
    }

    private static void empty(EconomyStore store, TradeEnv env, AccountId from, UUID heir) {
        List<Lot> held = store.vault().stacks(from);
        if (held.isEmpty()) return;
        store.vault().replaceAll(from, List.of());
        if (heir != null) for (Lot lot : held) VaultGoods.deliver(store, env, new PlayerAccountId(heir), lot);
    }
}
