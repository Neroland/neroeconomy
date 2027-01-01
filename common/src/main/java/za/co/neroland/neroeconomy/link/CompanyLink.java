package za.co.neroland.neroeconomy.link;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.server.MinecraftServer;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.company.shares.ShareViews;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * The {@code companies} section: the companies the requester works for or holds shares of, and no others.
 *
 * <p>A company is told apart by its logo and a handle that is new at every server start. Its name is free text a
 * player typed, so it stays in the game, and so does who else works there or holds shares. Somebody who only holds
 * shares sees what every buyer sees, never the company's credits or books.
 */
final class CompanyLink {
    /** Days of the books sent, newest first. */
    static final int MOST_DAYS = 14;
    private static final int HANDLE_LENGTH = 12;
    private static final UUID SALT = UUID.randomUUID();

    private CompanyLink() { }

    record View(boolean enabled, int invites, List<Row> companies, long asOf) { }

    /** @param inside what the staff may see; null for somebody who only holds shares
     *  @param market null for a company that is not listed */
    record Row(String handle, CompanyLogo logo, String role, int shares, int allShares, Inside inside, Market market) { }

    record Inside(long balance, int staff, long wage, long owed, List<Day> books) { }

    record Day(long daysAgo, long income, long wages, long costs, long shared, long profit) { }

    record Market(boolean paused, long last, long low, long high, long worth, long forSale, long wanted, int free,
            long lockedFor, List<Order> orders) { }

    record Order(boolean buy, int shares, long price, long endsIn, boolean waiting) { }

    static View none(long asOf) { return new View(CompanyWork.enabled(), 0, List.of(), asOf); }

    static View read(MinecraftServer server, UUID player) {
        if (EconomyHealth.frozen() || !CompanyWork.enabled()) return none(LinkReads.wallNow());
        EconomyStore store = EconomyStore.get(server);
        return read(store.companies(), store.shareMarket(), player, NeroEconomyCommon.CURRENCY_PROVIDER.now(),
                LinkReads.wallNow());
    }

    static View read(CompanySection companies, ShareMarket market, UUID player, long now, long asOf) {
        List<Row> rows = new ArrayList<>();
        for (Company one : companies.worksFor(player)) rows.add(row(companies, market, one, player, now));
        for (Company one : companies.sharesOnly(player)) rows.add(row(companies, market, one, player, now));
        return new View(true, companies.invitesOf(player, now).size(), List.copyOf(rows), asOf);
    }

    private static Row row(CompanySection companies, ShareMarket market, Company one, UUID player, long now) {
        CompanyRole role = one.role(player);
        Inside inside = null;
        if (one.may(player, CompanyPermission.VIEW)) {
            long today = Math.floorDiv(now, CompanyRules.DAY);
            List<Day> books = one.books().stream().limit(MOST_DAYS).map(day -> new Day(Math.max(0L, today - day.day()),
                    day.income(), day.wages(), day.costs(), day.shared(), day.profit())).toList();
            inside = new Inside(companies.balance(one), one.staffCount(), one.wage(player), one.owed(player), books);
        }
        ShareViews.Facts facts = market.facts(one.id(), now);
        Market shown = null;
        if (facts != null) {
            ShareViews.Own own = market.own(one.id(), player, now);
            shown = new Market(market.paused(), facts.last(), facts.low(), facts.high(), facts.worth(), facts.forSale(),
                    facts.wanted(), own.free(), Math.max(0L, own.lockedUntil() - now),
                    own.orders().stream().map(order -> new Order(order.buy(), order.shares(), order.price(),
                            Math.max(0L, order.endsAt() - now), order.waiting())).toList());
        }
        return new Row(handle(one.id()), one.logo(), role == null ? "investor" : role.name().toLowerCase(Locale.ROOT),
                one.shares(player), one.totalShares(), inside, shown);
    }

    /** Stands for a company until the server stops, and says nothing about its account. */
    private static String handle(UUID company) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(ByteBuffer.allocate(32).putLong(SALT.getMostSignificantBits()).putLong(SALT.getLeastSignificantBits())
                    .putLong(company.getMostSignificantBits()).putLong(company.getLeastSignificantBits()).array());
            return HexFormat.of().formatHex(sha.digest()).substring(0, HANDLE_LENGTH);
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("SHA-256 is missing", missing);
        }
    }

    static JsonObject json(View view) {
        JsonArray companies = new JsonArray();
        view.companies().stream().limit(LinkViews.MAX_ROWS).forEach(row -> companies.add(json(row)));
        JsonObject out = new JsonObject();
        out.addProperty("enabled", view.enabled());
        out.addProperty("invites", view.invites());
        out.add("companies", companies);
        out.addProperty("asOf", view.asOf());
        return out;
    }

    private static JsonObject json(Row row) {
        JsonObject logo = new JsonObject();
        logo.addProperty("symbol", row.logo().symbol());
        logo.addProperty("colour", row.logo().colour());
        logo.addProperty("back", row.logo().back());
        JsonObject out = new JsonObject();
        out.addProperty("handle", row.handle());
        out.add("logo", logo);
        out.addProperty("role", row.role());
        out.addProperty("shares", row.shares());
        out.addProperty("allShares", row.allShares());
        if (row.inside() != null) {
            Inside in = row.inside();
            JsonArray books = new JsonArray();
            in.books().forEach(day -> {
                JsonObject line = new JsonObject();
                line.addProperty("daysAgo", day.daysAgo());
                line.addProperty("income", day.income());
                line.addProperty("wages", day.wages());
                line.addProperty("costs", day.costs());
                line.addProperty("shared", day.shared());
                line.addProperty("profit", day.profit());
                books.add(line);
            });
            out.addProperty("balance", in.balance());
            out.addProperty("staff", in.staff());
            out.addProperty("wage", in.wage());
            out.addProperty("owed", in.owed());
            out.add("books", books);
        }
        if (row.market() != null) out.add("market", json(row.market()));
        return out;
    }

    private static JsonObject json(Market market) {
        JsonArray orders = new JsonArray();
        market.orders().stream().limit(LinkViews.MAX_ROWS).forEach(order -> {
            JsonObject line = new JsonObject();
            line.addProperty("side", order.buy() ? "buy" : "sell");
            line.addProperty("shares", order.shares());
            line.addProperty("price", order.price());
            line.addProperty("endsIn", order.endsIn());
            line.addProperty("waiting", order.waiting());
            orders.add(line);
        });
        JsonObject out = new JsonObject();
        out.addProperty("paused", market.paused());
        out.addProperty("last", market.last());
        out.addProperty("low", market.low());
        out.addProperty("high", market.high());
        out.addProperty("worth", market.worth());
        out.addProperty("forSale", market.forSale());
        out.addProperty("wanted", market.wanted());
        out.addProperty("free", market.free());
        out.addProperty("lockedFor", market.lockedFor());
        out.add("orders", orders);
        return out;
    }
}
