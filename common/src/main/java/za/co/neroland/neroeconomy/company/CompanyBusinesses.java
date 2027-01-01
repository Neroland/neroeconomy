package za.co.neroland.neroeconomy.company;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.server.MinecraftServer;

import za.co.neroland.nerolandcore.economy.Business;
import za.co.neroland.nerolandcore.economy.BusinessProvider;
import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * Companies as other mods see them through Neroland Core: an account to pay and a name, and nothing about who is
 * in one. While companies are switched off, or the economy is frozen, there are none, and whoever would have paid
 * a company pays its player instead.
 */
public final class CompanyBusinesses implements BusinessProvider {
    /** The running server's companies. */
    public static final BusinessProvider RUNNING = new CompanyBusinesses(CompanyBusinesses::section,
            () -> CompanyWork.enabled() && !EconomyHealth.frozen());

    private final Supplier<CompanySection> companies;
    private final BooleanSupplier open;

    CompanyBusinesses(Supplier<CompanySection> companies, BooleanSupplier open) {
        this.companies = companies;
        this.open = open;
    }

    private static CompanySection section() {
        MinecraftServer server = NeroEconomyCommon.CURRENCY_PROVIDER.serverOrNull();
        return server == null ? null : EconomyStore.get(server).companies();
    }

    @Override public List<Business> of(UUID player) {
        CompanySection section = player == null || !open.getAsBoolean() ? null : companies.get();
        if (section == null) return List.of();
        List<Business> out = new ArrayList<>();
        for (Company one : section.worksFor(player)) out.add(business(one));
        return List.copyOf(out);
    }

    @Override public Optional<Business> find(UUID account) {
        CompanySection section = account == null || !open.getAsBoolean() ? null : companies.get();
        return section == null ? Optional.empty() : Optional.ofNullable(section.get(account)).map(CompanyBusinesses::business);
    }

    private static Business business(Company one) { return new Business(one.id(), one.name()); }
}
