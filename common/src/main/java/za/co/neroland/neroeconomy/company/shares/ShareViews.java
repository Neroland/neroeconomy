package za.co.neroland.neroeconomy.company.shares;

import java.util.List;

/** What the share market tells a screen. Nothing in here says who offers, wants or holds shares. */
public final class ShareViews {
    private ShareViews() { }

    /** How far a company is from being allowed to list. {@code customers} stops at the number needed. */
    public record Bar(long days, long daysNeeded, long sales, long salesNeeded, int customers, int customersNeeded) {
        public boolean met() { return days >= daysNeeded && sales >= salesNeeded && customers >= customersNeeded; }
    }

    /**
     * What everybody may know about a listed company.
     *
     * @param last      the price of the last trade that counted
     * @param reference the price today's limits are measured from
     * @param low       lowest price allowed today
     * @param high      highest price allowed today
     * @param worth     what one share would pay if the company closed today; goods are not in it
     * @param shares    all shares there are
     * @param forSale   shares offered at prices allowed today
     * @param wanted    shares wanted at prices allowed today
     * @param newShares shares the company still offers that do not exist yet
     * @param backMost  the most a buy-back may pay for a share: what it is worth, rounded up, at least 1
     */
    public record Facts(long listedAt, long last, long reference, long low, long high, long worth, int shares,
            long forSale, long wanted, long newShares, long backMost) {
        /** The highest price of a buy-back today; 0 when a share is worth less than today's lowest price. */
        public long highestBuyBack() { return backMost < low ? 0L : Math.min(high, backMost); }
    }

    /** All orders of one side at one price, added up. */
    public record Level(long price, long shares) { }

    /**
     * What one player, or the company itself, has in a listed company.
     *
     * @param held        shares held, offered ones included
     * @param free        shares that can still be offered
     * @param founder     whether they held shares when it was listed
     * @param lockedUntil until when a founder cannot sell; 0 = they can
     * @param mostToBuy   how many more shares they may order
     */
    public record Own(int held, int free, boolean founder, long lockedUntil, int mostToBuy, List<OwnOrder> orders) { }

    /** One open order of the viewer. {@code waiting}: it cannot be filled at its price right now. */
    public record OwnOrder(long id, boolean buy, int shares, long price, long endsAt, boolean waiting) { }
}
