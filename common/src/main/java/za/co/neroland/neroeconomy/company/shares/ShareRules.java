package za.co.neroland.neroeconomy.company.shares;

import za.co.neroland.neroeconomy.config.EconomyConfig;

/**
 * The server's settings for the share market.
 *
 * @param enabled    whether companies may be listed and their shares traded; off, everything waits
 * @param days       days a company must exist before it may be listed
 * @param sales      credits it must have sold for to customers
 * @param customers  different customers it must have sold to
 * @param priceLimit how far, in percent, a price may move from the day before
 * @param wageCap    the daily wage cap, which also limits what a listed company pays a founder
 */
public record ShareRules(boolean enabled, int days, long sales, int customers, int priceLimit, long wageCap) {
    /** How long an order stands. */
    public static final long ORDER_DAYS = 7L;
    /** How long founders hold their shares after the listing. */
    public static final long LOCK_DAYS = 7L;
    /** Open orders one account may have for one company. */
    public static final int MOST_ORDERS = 5;
    /** What one holder who is no founder may have, open buy orders included, in percent. */
    public static final int MOST_HELD_PERCENT = 25;
    /** Shares a day between the same two accounts that count for the price. */
    public static final int PAIR_SHARES = 20;
    /** Most shares one company can ever have. */
    public static final int MOST_SHARES = 1_000_000;
    /** Highest price of one share. */
    public static final long MOST_PRICE = 1_000_000_000L;
    /** What a listed company may pay for goods, in percent of their market price. */
    public static final int PURCHASE_PERCENT = 150;

    public static ShareRules defaults() { return new ShareRules(true, 14, 10_000L, 5, 20, 1_000L); }

    public static ShareRules configured() {
        return new ShareRules(EconomyConfig.COMPANIES_ENABLED.get() && EconomyConfig.COMPANY_LISTING.get(),
                EconomyConfig.COMPANY_LISTING_DAYS.get(), EconomyConfig.COMPANY_LISTING_SALES.get(),
                EconomyConfig.COMPANY_LISTING_CUSTOMERS.get(), EconomyConfig.COMPANY_DAILY_PRICE_LIMIT.get(),
                EconomyConfig.COMPANY_WAGE_CAP.get());
    }
}
