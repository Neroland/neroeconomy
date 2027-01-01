package za.co.neroland.neroeconomy.company.shares;

import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.commodity.CommodityData;
import za.co.neroland.neroeconomy.commodity.CommodityDefinition;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * What a listed company may pay for goods and pay one person a day, so that nobody empties it past its other
 * shareholders. It holds whenever a company is listed, also while listing is switched off. Every question about
 * an account that is no listed company is answered at once with yes.
 */
public final class ListedSpending {
    /** Whether a purchase is allowed. */
    public enum Verdict { OK, PRICE_TOO_HIGH, DAILY_LIMIT }

    private final ShareMarket market;
    private ToLongFunction<String> prices;

    ListedSpending(ShareMarket market) { this.market = market; }

    /** Replaces where market prices come from; for tests. Milli-credits of one item, -1 for none. */
    public void setPrices(ToLongFunction<String> source) { prices = source; }

    // --- goods -------------------------------------------------------------------------------

    /**
     * Whether {@code buyer} may pay {@code total} for goods at {@code unitPrice} each: at most 150 % of their
     * market price, or, for goods without one and modified goods, the wage cap a day in total.
     */
    public Verdict check(AccountId buyer, String item, boolean pristine, long unitPrice, long total, long now) {
        Listing row = row(buyer, now);
        if (row == null) return Verdict.OK;
        long price = pristine ? price(item) : -1L;
        if (price > 0L) return unitPrice <= most(price) ? Verdict.OK : Verdict.PRICE_TOO_HIGH;
        return total <= market.rules().wageCap() - row.unpriced ? Verdict.OK : Verdict.DAILY_LIMIT;
    }

    /** Counts a purchase that has gone through. */
    public void bought(AccountId buyer, String item, boolean pristine, long total, long now) {
        Listing row = row(buyer, now);
        if (row == null || total <= 0L || pristine && price(item) > 0L) return;
        row.unpriced = ShareMarket.saturated(row.unpriced, total);
        market.changed(row);
    }

    /** Counts a purchase order that has been placed, and remembers by its id how much it counted for. */
    public void ordered(AccountId buyer, UUID order, String item, long total, long now) {
        Listing row = row(buyer, now);
        if (row == null || total <= 0L || price(item) > 0L) return;
        row.unpriced = ShareMarket.saturated(row.unpriced, total);
        row.counted.merge(order, total, ShareMarket::saturated);
        market.changed(row);
    }

    /** Takes back what an order that was cancelled or ran out had not spent, but only if it was counted today. */
    public void returned(AccountId buyer, UUID order, long total, long now) {
        Listing row = row(buyer, now);
        Long counted = row == null ? null : row.counted.remove(order);
        if (counted == null || total <= 0L) return;
        row.unpriced = Math.max(0L, row.unpriced - Math.min(total, counted));
        market.changed(row);
    }

    /** The highest whole-credit price allowed for goods worth {@code price} milli-credits. */
    private static long most(long price) {
        long scaled = price > Long.MAX_VALUE / ShareRules.PURCHASE_PERCENT ? Long.MAX_VALUE / 100_000L
                : price * ShareRules.PURCHASE_PERCENT / 100_000L;
        return Math.max(1L, scaled);
    }

    private long price(String item) {
        if (prices != null) return prices.applyAsLong(item);
        CommodityDefinition commodity = CommodityData.loaded().forItem(item);
        if (commodity == null) return -1L;
        EconomyStore store = market.store();
        long now = store == null ? -1L : store.houses().referenceMillis(commodity.key());
        return now > 0L ? now : Math.multiplyExact((long) commodity.referencePrice(), 1_000L);
    }

    // --- jobs that bring the company goods -----------------------------------------------------

    /**
     * Whether a listed company may pay {@code payout} now for delivered goods, given as item and count. It is a
     * purchase like any other: 150 % of the market price for goods that have one, the rest of the day's limit for
     * goods that have none.
     */
    public Verdict checkGoods(UUID company, Map<String, Integer> goods, long payout, long now) {
        Listing row = market.listedRow(company, now);
        return row == null ? Verdict.OK : goods(goods, payout, row.unpriced);
    }

    /** Whether that could be paid on a day on which nothing else was bought. */
    public Verdict everGoods(UUID company, Map<String, Integer> goods, long payout, long now) {
        return market.listedRow(company, now) == null ? Verdict.OK : goods(goods, payout, 0L);
    }

    public void boughtGoods(UUID company, Map<String, Integer> goods, long payout, long now) {
        Listing row = market.listedRow(company, now);
        long rest = row == null ? 0L : Math.max(0L, payout - pricedMost(goods));
        if (rest == 0L) return;
        row.unpriced = ShareMarket.saturated(row.unpriced, rest);
        market.changed(row);
    }

    private Verdict goods(Map<String, Integer> goods, long payout, long spent) {
        long rest = payout - pricedMost(goods);
        if (rest <= 0L) return Verdict.OK;
        if (goods.keySet().stream().allMatch(item -> price(item) > 0L)) return Verdict.PRICE_TOO_HIGH;
        return rest <= market.rules().wageCap() - spent ? Verdict.OK : Verdict.DAILY_LIMIT;
    }

    private long pricedMost(Map<String, Integer> goods) {
        long sum = 0L;
        for (Map.Entry<String, Integer> one : goods.entrySet()) {
            long price = price(one.getKey());
            if (price <= 0L) continue;
            long most = most(price);
            int count = Math.max(0, one.getValue());
            sum = ShareMarket.saturated(sum, count > 0 && most > Long.MAX_VALUE / count ? Long.MAX_VALUE : most * count);
        }
        return sum;
    }

    // --- people ------------------------------------------------------------------------------

    /** What a listed company may still pay {@code player} today in wages and for jobs; no limit for any other company. */
    public long payLeft(UUID company, UUID player, long now) {
        Listing row = market.listedRow(company, now);
        return row == null ? Long.MAX_VALUE
                : Math.max(0L, market.rules().wageCap() - row.dayPay.getOrDefault(player, 0L));
    }

    /** The most one person could ever be paid for one job of this company. */
    public long mostForJob(UUID company, long now) {
        return market.listedRow(company, now) == null ? Long.MAX_VALUE : market.rules().wageCap();
    }

    public void paid(UUID company, UUID player, long amount, long now) {
        Listing row = market.listedRow(company, now);
        if (row == null || amount <= 0L) return;
        row.dayPay.merge(player, amount, ShareMarket::saturated);
        market.changed(row);
    }

    private Listing row(AccountId buyer, long now) {
        return buyer instanceof CompanyAccountId company ? market.listedRow(company.id(), now) : null;
    }
}
