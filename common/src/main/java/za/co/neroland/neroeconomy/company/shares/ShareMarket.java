package za.co.neroland.neroeconomy.company.shares;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Supplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.api.SystemAccountId;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomySection;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.economy.EscrowHolder;
import za.co.neroland.neroeconomy.economy.EscrowMath;
import za.co.neroland.neroeconomy.economy.LedgerPlan;
import za.co.neroland.neroeconomy.economy.LedgerResult;
import za.co.neroland.neroeconomy.economy.TransactionType;

/**
 * The stock market for player companies: who is listed, every open order for shares, and the matching. Shares
 * themselves stay in {@link Company#shares()}; this section moves them only together with the credits that pay for
 * them. Credits behind buy orders are in escrow, and {@link #escrowObligations} is their sum.
 *
 * <p>An order is matched with the best price on the other side, the older order first, at the price of the one
 * that was there before. An order outside today's price limits waits until the limits reach it.
 */
public final class ShareMarket extends EconomySection implements EscrowHolder {
    static final long DAY = 86_400_000L;

    public static final Codec<ShareMarket> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.optionalFieldOf("next", 1L).forGetter(m -> m.next),
            Listing.CODEC.listOf().fieldOf("rows").forGetter(m -> List.copyOf(m.rows.values())))
            .apply(i, ShareMarket::load));

    private final Map<UUID, Listing> rows = new LinkedHashMap<>();
    private final ListedSpending spending = new ListedSpending(this);
    private Supplier<ShareRules> rules = ShareRules::configured;
    private long next = 1L;
    private long revision;

    public ShareMarket() { }

    /** Replaces the server's settings; for tests. */
    public void setRules(Supplier<ShareRules> source) { rules = source; }

    public ShareRules rules() { return rules.get(); }
    /** What a listed company may pay for goods and to one person a day. */
    public ListedSpending spending() { return spending; }
    /** Goes up with every change, so an open screen knows when to build itself again. */
    public synchronized long revision() { return revision; }
    /** The same for the trade in one company's shares only. */
    public synchronized long revision(UUID company) {
        Listing row = company == null ? null : rows.get(company);
        return row == null ? -1L : row.revision;
    }
    /** An order's number is never used twice, so the counter is kept even when no company is left. */
    @Override public synchronized boolean isEmpty() { return rows.isEmpty() && next == 1L; }

    @Override public synchronized long escrowObligations() {
        long sum = 0L;
        for (Listing row : rows.values()) for (ShareOrder order : row.orders) sum = EscrowMath.total(sum, order.escrow());
        return sum;
    }

    // --- reading -----------------------------------------------------------------------------

    public synchronized boolean isListed(UUID company) {
        Listing row = rows.get(company);
        return row != null && row.listed();
    }

    /** Every listed company, the one listed first first. */
    public synchronized List<UUID> listed() {
        List<Listing> out = new ArrayList<>();
        for (Listing row : rows.values()) if (row.listed()) out.add(row);
        out.sort(Comparator.comparingLong(row -> row.listedAt));
        return out.stream().map(row -> row.company).toList();
    }

    /** Whether nothing is traded or voted on right now: listing or companies are switched off, or the market is closed. */
    public boolean paused() { return !rules().enabled() || marketClosed() || EconomyHealth.frozen(); }

    public synchronized ShareViews.Bar bar(UUID id, long now) {
        ShareRules set = rules();
        Company company = company(id);
        Listing row = rows.get(id);
        int counted = row == null ? 0 : row.met ? set.customers() : Math.min(set.customers(), row.customers.size());
        return new ShareViews.Bar(company == null ? 0L : Math.max(0L, (now - company.foundedAt()) / DAY), set.days(),
                row == null ? 0L : row.sales, set.sales(), counted, set.customers());
    }

    /** What everybody may know about a listed company; null for one that is not listed. */
    public synchronized ShareViews.Facts facts(UUID id, long now) {
        Listing row = listedRow(id, now);
        Company company = company(id);
        if (row == null || company == null) return null;
        long sale = 0L;
        long wanted = 0L;
        long fresh = 0L;
        for (ShareOrder order : row.orders) {
            if (!order.buy() && order.account().equals(id)) fresh += order.shares();
            if (waits(row, company, order)) continue;
            if (order.buy()) wanted += order.shares();
            else sale += order.shares();
        }
        return new ShareViews.Facts(row.listedAt, row.last, row.reference, low(row), high(row), worth(company),
                company.totalShares(), sale, wanted, fresh, backMost(row, company));
    }

    /**
     * What one share would pay if the company closed today: its free credits, and what its own buy-back still
     * holds, over all shares.
     */
    public synchronized long worth(Company company) {
        int total = company.totalShares();
        CompanySection companies = companies();
        return total <= 0 || companies == null ? 0L : closingCredits(rows.get(company.id()), company) / total;
    }

    private long closingCredits(Listing row, Company company) {
        long sum = companies().free(company);
        if (row != null) for (ShareOrder order : row.orders)
            if (order.buy() && order.account().equals(row.company)) sum = saturated(sum, order.escrow());
        return sum;
    }

    /**
     * The most a buy-back may pay for one share: what it is worth, rounded up, and at least a credit. So the owner
     * cannot move the company's credits to one shareholder past the others.
     */
    private long backMost(Listing row, Company company) {
        int total = company.totalShares();
        if (total <= 0) return 1L;
        long sum = closingCredits(row, company);
        return Math.max(1L, sum / total + (sum % total > 0L ? 1L : 0L));
    }

    /** Whether an order cannot be filled now: outside today's limits, or a buy-back above what a share is worth. */
    private boolean waits(Listing row, Company company, ShareOrder order) {
        return !inBand(row, order.price())
                || order.buy() && order.account().equals(row.company) && order.price() > backMost(row, company);
    }

    /** The best offers of one side within today's limits, each price added up, best first. */
    public synchronized List<ShareViews.Level> levels(UUID id, boolean buy, int most, long now) {
        Listing row = listedRow(id, now);
        Company company = company(id);
        if (row == null || company == null) return List.of();
        TreeMap<Long, Long> sums = new TreeMap<>(buy ? Comparator.<Long>reverseOrder() : Comparator.<Long>naturalOrder());
        for (ShareOrder order : row.orders)
            if (order.buy() == buy && !waits(row, company, order)) {
                sums.merge(order.price(), (long) order.shares(), Long::sum);
            }
        return sums.entrySet().stream().limit(most).map(one -> new ShareViews.Level(one.getKey(), one.getValue())).toList();
    }

    /** What {@code account}, a player or the company itself, has in a listed company; null when it is not listed. */
    public synchronized ShareViews.Own own(UUID id, UUID account, long now) {
        Listing row = listedRow(id, now);
        Company company = company(id);
        if (row == null || company == null) return null;
        List<ShareViews.OwnOrder> orders = new ArrayList<>();
        for (ShareOrder order : row.orders) if (order.account().equals(account))
            orders.add(new ShareViews.OwnOrder(order.id(), order.buy(), order.shares(), order.price(), order.endsAt(),
                    waits(row, company, order)));
        boolean founder = row.founders.contains(account);
        long locked = row.listedAt + ShareRules.LOCK_DAYS * DAY;
        return new ShareViews.Own(company.shares(account), freeShares(row, company, account), founder,
                founder && now < locked ? locked : 0L, mostToBuy(row, company, account), orders);
    }

    // --- the way to a listing ----------------------------------------------------------------

    /** Counts a sale of a company that is not listed yet, when the buyer is a player from outside it. */
    public synchronized void sold(AccountId seller, AccountId buyer, long amount) {
        if (amount <= 0L || !(seller instanceof CompanyAccountId id) || !(buyer instanceof PlayerAccountId player)) return;
        Company company = company(id.id());
        ShareRules set = rules();
        if (company == null || !set.enabled() || isListed(id.id()) || company.role(player.playerId()) != null
                || company.shares(player.playerId()) > 0) return;
        Listing row = rows.computeIfAbsent(id.id(), Listing::new);
        row.sales = saturated(row.sales, amount);
        if (!row.met) {
            row.customers.add(player.playerId());
            if (row.customers.size() >= set.customers()) {
                row.met = true;
                row.customers.clear();
            }
        }
        changed(row);
    }

    /** Somebody joined the staff: they are no customer any more. */
    public synchronized void joined(UUID company, UUID player) {
        Listing row = rows.get(company);
        if (row != null && row.customers.remove(player)) changed(row);
    }

    /** Puts a company on the market with {@code shares} new shares at {@code price}. There is no way back but closing. */
    public synchronized CompanyResult list(UUID id, UUID by, int shares, long price, long now) {
        Company company = company(id);
        if (company == null) return CompanyResult.NO_COMPANY;
        if (!company.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        CompanyResult open = open();
        if (open != CompanyResult.OK) return open;
        if (isListed(id)) return CompanyResult.ALREADY_LISTED;
        if (!bar(id, now).met()) return CompanyResult.NOT_READY_TO_LIST;
        CompanyResult fits = newShares(company, 0L, shares, price);
        if (fits != CompanyResult.OK) return fits;
        Listing row = rows.computeIfAbsent(id, Listing::new);
        row.met = true;
        row.customers.clear();
        row.listedAt = now;
        row.founders.addAll(company.shares().keySet());
        row.last = price;
        row.reference = price;
        row.day = day(now);
        companies().onListed(company);
        row.orders.add(new ShareOrder(next++, id, false, shares, price, now));
        changed(row);
        return CompanyResult.OK;
    }

    /** Whether this many new shares at this price may be offered at all: no more than there are already. */
    private static CompanyResult newShares(Company company, long offered, int shares, long price) {
        if (shares < 1 || price < 1L) return CompanyResult.TOO_LITTLE;
        return price > ShareRules.MOST_PRICE || shares > mostNew(company, offered)
                ? CompanyResult.TOO_MUCH : CompanyResult.OK;
    }

    /** How many new shares may be offered now, next to the {@code offered} ones nobody has bought yet. */
    private static long mostNew(Company company, long offered) {
        long total = company.totalShares();
        return Math.max(0L, Math.min(total, ShareRules.MOST_SHARES - total - offered));
    }

    /** Whether the shareholders may be asked for this many new shares at this price. */
    public synchronized CompanyResult mayIssue(Company company, int shares, long price, long now) {
        CompanyResult open = open();
        if (open != CompanyResult.OK) return open;
        Listing row = listedRow(company.id(), now);
        if (row == null) return CompanyResult.NOT_LISTED;
        CompanyResult fits = newShares(company, companyOrder(row, false), shares, price);
        if (fits != CompanyResult.OK) return fits;
        return inBand(row, price) ? CompanyResult.OK : CompanyResult.OUTSIDE_LIMITS;
    }

    /**
     * Offers the new shares the shareholders have agreed to, or as many of them as are allowed by now. A buy-back
     * that is still open ends first. The price may have left the limits since the vote began; the order then waits
     * like any other.
     */
    public synchronized void issue(Company company, int shares, long price, long now) {
        Listing row = listedRow(company.id(), now);
        if (row == null || price < 1L) return;
        int allowed = (int) Math.min(shares, mostNew(company, companyOrder(row, false)));
        if (allowed < 1) return;
        for (ShareOrder order : List.copyOf(row.orders))
            if (order.buy() && order.account().equals(row.company) && !end(row, order)) return;
        row.orders.add(new ShareOrder(next++, row.company, false, allowed, price, now));
        match(row, company, now);
        changed(row);
    }

    // --- orders ------------------------------------------------------------------------------

    /** Orders shares for a player. All it could cost goes into escrow; whatever it turns out cheaper comes back. */
    public synchronized CompanyResult placeBuy(UUID id, UUID player, int shares, long price, long now) {
        if (player == null || CompanyAccountId.isCompany(player)) return CompanyResult.NOT_ALLOWED;
        Listing row = listedRow(id, now);
        Company company = company(id);
        CompanyResult fits = order(row, company, player, shares, price);
        if (fits != CompanyResult.OK) return fits;
        if (shares > mostToBuy(row, company, player)) return CompanyResult.SHARE_LIMIT;
        return buy(row, company, player, shares, price, now);
    }

    /**
     * Orders shares for the company itself, to take them out of the world. Only credits not owed in wages can pay,
     * and no more than a share is worth.
     */
    public synchronized CompanyResult buyBack(UUID id, UUID by, int shares, long price, long now) {
        Listing row = listedRow(id, now);
        Company company = company(id);
        if (company != null && !company.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        CompanyResult fits = order(row, company, id, shares, price);
        if (fits != CompanyResult.OK) return fits;
        if (companyOrder(row, false) > 0L) return CompanyResult.COMPANY_ORDER_OPEN;
        if (price > backMost(row, company)) return CompanyResult.OVER_WORTH;
        // One share always has to remain, or the company would belong to nobody.
        if (companyOrder(row, true) + shares >= company.totalShares()) return CompanyResult.TOO_MUCH;
        if (companies().free(company) < shares * price) return CompanyResult.NO_CREDITS;
        return buy(row, company, id, shares, price, now);
    }

    private CompanyResult buy(Listing row, Company company, UUID account, int shares, long price, long now) {
        // Player-facing on purpose: starting credits that have not vested buy no shares.
        LedgerResult paid = store().execute(LedgerPlan.builder().movePlayerFacing(account(account), SystemAccountId.ESCROW,
                shares * price, TransactionType.COMPANY_SHARE_ESCROW).build());
        if (!paid.ok()) return paid == LedgerResult.INSUFFICIENT_FUNDS || paid == LedgerResult.FUNDS_LOCKED
                ? CompanyResult.NO_CREDITS : CompanyResult.FAILED;
        row.orders.add(new ShareOrder(next++, account, true, shares, price, now));
        match(row, company, now);
        changed(row);
        return CompanyResult.OK;
    }

    /** Offers shares a player holds. They stay theirs, with dividends and votes, until somebody buys them. */
    public synchronized CompanyResult placeSell(UUID id, UUID player, int shares, long price, long now) {
        if (player == null || CompanyAccountId.isCompany(player)) return CompanyResult.NOT_ALLOWED;
        Listing row = listedRow(id, now);
        Company company = company(id);
        CompanyResult fits = order(row, company, player, shares, price);
        if (fits != CompanyResult.OK) return fits;
        if (shares > freeShares(row, company, player)) return CompanyResult.NOT_ENOUGH_SHARES;
        if (row.founders.contains(player) && now < row.listedAt + ShareRules.LOCK_DAYS * DAY) return CompanyResult.FOUNDER_LOCK;
        row.orders.add(new ShareOrder(next++, player, false, shares, price, now));
        match(row, company, now);
        changed(row);
        return CompanyResult.OK;
    }

    /** What every new order has to pass. */
    private CompanyResult order(Listing row, Company company, UUID account, int shares, long price) {
        if (company == null) return CompanyResult.NO_COMPANY;
        CompanyResult open = open();
        if (open != CompanyResult.OK) return open;
        if (row == null) return CompanyResult.NOT_LISTED;
        if (shares < 1 || price < 1L) return CompanyResult.TOO_LITTLE;
        if (shares > ShareRules.MOST_SHARES || price > ShareRules.MOST_PRICE) return CompanyResult.TOO_MUCH;
        if (!inBand(row, price)) return CompanyResult.OUTSIDE_LIMITS;
        int mine = 0;
        for (ShareOrder order : row.orders) if (order.account().equals(account)) mine++;
        return mine >= ShareRules.MOST_ORDERS ? CompanyResult.TOO_MANY_ORDERS : CompanyResult.OK;
    }

    /**
     * Ends an open order: what a buy order has left in escrow goes back. Whoever placed it may, and the owner for
     * the company's own. Works while trading is switched off.
     */
    public synchronized CompanyResult cancel(UUID id, UUID by, long order, long now) {
        Listing row = listedRow(id, now);
        Company company = company(id);
        if (row == null || company == null) return CompanyResult.NOT_LISTED;
        for (ShareOrder one : row.orders) if (one.id() == order) {
            boolean mine = one.account().equals(by) || one.account().equals(id) && company.may(by, CompanyPermission.OWN);
            if (!mine) return CompanyResult.NOT_ALLOWED;
            if (!end(row, one)) return CompanyResult.FAILED;
            changed(row);
            return CompanyResult.OK;
        }
        return CompanyResult.NO_ORDER;
    }

    // --- matching ----------------------------------------------------------------------------

    private void match(Listing row, Company company, long now) {
        if (paused()) return;
        Set<Long> stuck = new HashSet<>();
        while (true) {
            ShareOrder[] pair = pair(row, company, stuck);
            if (pair == null) return;
            // Only a payee whose account is full can get here; the order waits, the others go on.
            if (fill(row, company, pair[0], pair[1])) continue;
            boolean nothingLeft = pair[0].account().equals(row.company) && company.totalShares() <= 1;
            stuck.add(pair[nothingLeft ? 0 : 1].id());
        }
    }

    /** The best buy and sell order that can meet: best price first, then the older one. */
    private ShareOrder[] pair(Listing row, Company company, Set<Long> stuck) {
        List<ShareOrder> buys = new ArrayList<>();
        List<ShareOrder> sells = new ArrayList<>();
        for (ShareOrder order : row.orders)
            if (!stuck.contains(order.id()) && !waits(row, company, order)) (order.buy() ? buys : sells).add(order);
        buys.sort(Comparator.comparingLong((ShareOrder one) -> -one.price()).thenComparingLong(ShareOrder::id));
        sells.sort(Comparator.comparingLong(ShareOrder::price).thenComparingLong(ShareOrder::id));
        for (ShareOrder buy : buys) for (ShareOrder sell : sells) {
            if (sell.price() > buy.price()) break;
            if (!sell.account().equals(buy.account())) return new ShareOrder[] {buy, sell};
        }
        return null;
    }

    private boolean fill(Listing row, Company company, ShareOrder buy, ShareOrder sell) {
        boolean fresh = sell.account().equals(row.company);
        boolean back = buy.account().equals(row.company);
        int count = Math.min(buy.shares(), sell.shares());
        if (back) count = Math.min(count, company.totalShares() - 1);
        if (!fresh) count = Math.min(count, company.shares(sell.account()));
        if (count <= 0) return false;
        long price = buy.id() < sell.id() ? buy.price() : sell.price();
        TransactionType type = fresh ? TransactionType.COMPANY_SHARE_ISSUE
                : back ? TransactionType.COMPANY_SHARE_BUYBACK : TransactionType.COMPANY_SHARE_TRADE;
        if (!store().execute(LedgerPlan.of(SystemAccountId.ESCROW, account(sell.account()), count * price, type)).ok())
            return false;
        companies().moveShares(company, fresh ? null : sell.account(), back ? null : buy.account(), count);
        replace(row, buy, count);
        replace(row, sell, count);
        giveBack(buy.account(), count * (buy.price() - price));
        // A company must not set the price of its own shares by buying them back.
        if (!back) count(row, buy.account(), sell.account(), count, price);
        changed(row);
        return true;
    }

    private static void replace(Listing row, ShareOrder order, int filled) {
        int at = row.orders.indexOf(order);
        if (order.shares() == filled) row.orders.remove(at);
        else row.orders.set(at, order.less(filled));
    }

    /** The first shares of a day between two accounts move the price, the rest do not: friends cannot trade it up. */
    private static void count(Listing row, UUID buyer, UUID seller, int shares, long price) {
        for (int i = 0; i < row.pairs.size(); i++) {
            Listing.Pair pair = row.pairs.get(i);
            if (!pair.of(buyer, seller)) continue;
            if (pair.shares() < ShareRules.PAIR_SHARES) row.last = price;
            row.pairs.set(i, new Listing.Pair(pair.one(), pair.two(), pair.shares() + shares));
            return;
        }
        row.last = price;
        row.pairs.add(new Listing.Pair(buyer, seller, shares));
    }

    // --- time --------------------------------------------------------------------------------

    /** What is kept for one day only goes when the day is over, also while companies or listing are switched off. */
    public synchronized void rollDays(long now) {
        for (Listing row : rows.values()) if (row.roll(day(now))) changed(row);
    }

    /** Once a simulation step: orders that have run out end, and orders a new day has brought together meet. */
    public synchronized void housekeeping(long now) {
        if (EconomyHealth.frozen()) return;
        boolean enabled = rules().enabled();
        for (Listing row : rows.values()) {
            // Also while listing is off: who traded with whom today is kept for that day only.
            if (row.roll(day(now))) changed(row);
            Company company = company(row.company);
            if (!enabled || !row.listed() || company == null) continue;
            for (ShareOrder order : List.copyOf(row.orders))
                if (now >= order.endsAt() && end(row, order)) changed(row);
            match(row, company, now);
        }
    }

    // --- leaving -----------------------------------------------------------------------------

    /** A company closes: every order for its shares ends and its row goes. */
    public synchronized void closed(UUID company) {
        Listing row = rows.get(company);
        if (row == null) return;
        for (ShareOrder order : List.copyOf(row.orders)) endForGood(row, order);
        rows.remove(company);
        changed();
    }

    /** Erases a player from every row. Their orders end first, so their credits are back before the ledger forgets them. */
    public synchronized void forgetPlayer(UUID player) {
        for (Listing row : rows.values()) {
            for (ShareOrder order : List.copyOf(row.orders)) if (order.account().equals(player)) endForGood(row, order);
            row.customers.remove(player);
            row.founders.remove(player);
            row.dayPay.remove(player);
            row.pairs.removeIf(pair -> pair.one().equals(player) || pair.two().equals(player));
            row.revision++;
        }
        changed();
    }

    /** What the share market keeps about one player, company by company. */
    public synchronized JsonArray exportFor(UUID player) {
        JsonArray out = new JsonArray();
        for (Listing row : rows.values()) {
            JsonObject one = new JsonObject();
            if (row.customers.contains(player)) one.addProperty("counted_as_customer", true);
            if (row.founders.contains(player)) one.addProperty("founder", true);
            if (row.dayPay.containsKey(player)) one.addProperty("paid_that_day", row.dayPay.get(player));
            int traded = 0;
            for (Listing.Pair pair : row.pairs)
                if (pair.one().equals(player) || pair.two().equals(player)) traded += pair.shares();
            if (traded > 0) one.addProperty("shares_traded_that_day", traded);
            JsonArray orders = new JsonArray();
            for (ShareOrder order : row.orders) if (order.account().equals(player)) {
                JsonObject open = new JsonObject();
                open.addProperty("side", order.buy() ? "buy" : "sell");
                open.addProperty("shares", order.shares());
                open.addProperty("price", order.price());
                open.addProperty("placed_at", order.at());
                orders.add(open);
            }
            if (!orders.isEmpty()) one.add("orders", orders);
            if (one.size() == 0) continue;
            Company company = company(row.company);
            if (company != null) one.addProperty("company", company.name());
            out.add(one);
        }
        return out;
    }

    // --- helpers -----------------------------------------------------------------------------

    private CompanyResult open() {
        if (!rules().enabled()) return CompanyResult.TRADING_OFF;
        if (marketClosed()) return CompanyResult.MARKET_CLOSED;
        return EconomyHealth.frozen() ? CompanyResult.FAILED : CompanyResult.OK;
    }

    /** Takes an order off the market and pays back what it holds; false, with nothing changed, when that is refused. */
    private boolean end(Listing row, ShareOrder order) {
        if (!giveBack(order.account(), order.escrow())) return false;
        row.orders.remove(order);
        return true;
    }

    /** The same for a player or company that is going: what cannot be paid back goes to the Reserve. */
    private void endForGood(Listing row, ShareOrder order) {
        if (!end(row, order)) {
            row.orders.remove(order);
            if (ledger() != null) ledger().sweepErasedEscrow(order.escrow());
        }
        changed(row);
    }

    /** Pays credits back out of escrow, or books them as a claim for a player whose account cannot take them. */
    private boolean giveBack(UUID account, long amount) {
        if (amount <= 0L) return true;
        EconomyStore store = store();
        if (store == null || EconomyHealth.frozen()) return false;
        return store.execute(LedgerPlan.of(SystemAccountId.ESCROW, account(account), amount,
                TransactionType.COMPANY_SHARE_REFUND)).ok()
                || !CompanyAccountId.isCompany(account)
                && store.market().addCreditClaim(account, amount, TransactionType.COMPANY_SHARE_REFUND)
                || store.execute(LedgerPlan.of(SystemAccountId.ESCROW, SystemAccountId.RESERVE, amount,
                TransactionType.COMPANY_SHARE_REFUND)).ok();
    }

    /** How many shares the company itself still offers, or still wants back. */
    private static long companyOrder(Listing row, boolean buy) {
        long sum = 0L;
        for (ShareOrder order : row.orders)
            if (order.buy() == buy && order.account().equals(row.company)) sum += order.shares();
        return sum;
    }

    private static int ordered(Listing row, UUID account, boolean buy) {
        long sum = 0L;
        for (ShareOrder order : row.orders) if (order.buy() == buy && order.account().equals(account)) sum += order.shares();
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    private static int freeShares(Listing row, Company company, UUID account) {
        return Math.max(0, company.shares(account) - ordered(row, account, false));
    }

    /** How many more shares an account may order: nobody but a founder gets past a quarter of the company. */
    private static int mostToBuy(Listing row, Company company, UUID account) {
        if (row.founders.contains(account)) return ShareRules.MOST_SHARES;
        long most = (long) company.totalShares() * ShareRules.MOST_HELD_PERCENT / 100L;
        return (int) Math.max(0L, most - company.shares(account) - ordered(row, account, true));
    }

    private long step(Listing row) {
        return Math.max(1L, row.reference / 100L * rules().priceLimit() + row.reference % 100L * rules().priceLimit() / 100L);
    }

    private long low(Listing row) { return Math.max(1L, row.reference - step(row)); }
    private long high(Listing row) { return Math.min(ShareRules.MOST_PRICE, row.reference + step(row)); }
    private boolean inBand(Listing row, long price) { return price >= low(row) && price <= high(row); }

    /** The row of a listed company on the day of {@code now}; null for any other. */
    synchronized Listing listedRow(UUID company, long now) {
        Listing row = company == null ? null : rows.get(company);
        if (row == null || !row.listed()) return null;
        if (row.roll(day(now))) changed(row);
        return row;
    }

    EconomyStore store() { return owner(); }
    private CompanySection companies() { return owner() == null ? null : owner().companies(); }
    private Company company(UUID id) { return companies() == null ? null : companies().get(id); }
    private static long day(long now) { return Math.floorDiv(now, DAY); }

    private static AccountId account(UUID id) {
        return CompanyAccountId.isCompany(id) ? new CompanyAccountId(id) : new PlayerAccountId(id);
    }

    static long saturated(long a, long b) {
        long sum = a + b;
        return sum < 0L ? Long.MAX_VALUE : sum;
    }

    synchronized void changed(Listing row) {
        row.revision++;
        changed();
    }

    private void changed() {
        revision++;
        setDirty();
    }

    private static ShareMarket load(long next, List<Listing> rows) {
        ShareMarket market = new ShareMarket();
        market.next = Math.max(1L, next);
        for (Listing row : rows) {
            market.rows.put(row.company, row);
            for (ShareOrder order : row.orders) market.next = Math.max(market.next, order.id() + 1L);
        }
        return market;
    }
}
