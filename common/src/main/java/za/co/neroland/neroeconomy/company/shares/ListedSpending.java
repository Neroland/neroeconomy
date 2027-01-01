package za.co.neroland.neroeconomy.company.shares;

import java.util.UUID;
import java.util.function.ToLongFunction;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.commodity.CommodityData;
import za.co.neroland.neroeconomy.commodity.CommodityDefinition;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * What a listed company may pay for goods and pay its founders, so that nobody empties it past its other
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
        market.changed();
    }

    /** Takes back what an order that was cancelled or ran out had not spent. */
    public void returned(AccountId buyer, String item, long total, long now) {
        Listing row = row(buyer, now);
        if (row == null || total <= 0L || row.unpriced == 0L || price(item) > 0L) return;
        row.unpriced = Math.max(0L, row.unpriced - total);
        market.changed();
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

    // --- founders ----------------------------------------------------------------------------

    /** What the company may still pay {@code player} today in wages and for jobs; no limit unless they are a founder. */
    public long founderPayLeft(UUID company, UUID player, long now) {
        Listing row = market.listedRow(company, now);
        if (row == null || !row.founders.contains(player)) return Long.MAX_VALUE;
        return Math.max(0L, market.rules().wageCap() - row.founderPay.getOrDefault(player, 0L));
    }

    /** The most {@code player} could ever be paid for one job of this company. */
    public long mostForJob(UUID company, UUID player, long now) {
        Listing row = market.listedRow(company, now);
        return row == null || !row.founders.contains(player) ? Long.MAX_VALUE : market.rules().wageCap();
    }

    public void paid(UUID company, UUID player, long amount, long now) {
        Listing row = market.listedRow(company, now);
        if (row == null || amount <= 0L || !row.founders.contains(player)) return;
        row.founderPay.merge(player, amount, ShareMarket::saturated);
        market.changed();
    }

    private Listing row(AccountId buyer, long now) {
        return buyer instanceof CompanyAccountId company ? market.listedRow(company.id(), now) : null;
    }
}
