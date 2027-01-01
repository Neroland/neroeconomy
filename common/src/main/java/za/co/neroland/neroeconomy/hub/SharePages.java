package za.co.neroland.neroeconomy.hub;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.shares.ShareViews;

/**
 * What the Company tab's Shares page and the Invest tab's page of one player company have in common: the
 * header numbers of a listed company, of the viewer's own side of it and of a running vote, and the rows for
 * offers and orders. Pure. Offers are a price and a number; nothing here says who made one, who owns shares
 * or who voted, apart from the viewer.
 */
public final class SharePages {
    /** Offers shown on each side. */
    public static final int LEVELS = 3;

    // --- header names: the company ---------------------------------------------------------------
    public static final String LISTED = "s_listed";
    /** 1 while nothing can be traded or voted on. */
    public static final String PAUSED = "s_paused";
    public static final String LAST = "s_last";
    public static final String LOW = "s_low";
    public static final String HIGH = "s_high";
    public static final String WORTH = "s_worth";
    public static final String TOTAL = "s_total";
    public static final String FOR_SALE = "s_for_sale";
    public static final String WANTED = "s_wanted";
    /** The highest price of a buy-back today, 0 for none possible; on the company's own page only. */
    public static final String BACK_MOST = "s_back_most";
    /** New shares the company itself still offers. */
    public static final String NEW = "s_new";

    // --- header names: the viewer ----------------------------------------------------------------
    public static final String HELD = "s_held";
    public static final String FREE = "s_free";
    public static final String FOUNDER = "s_founder";
    /** Milliseconds until a founder may sell; 0 when they may. */
    public static final String LOCK_LEFT = "s_lock_left";
    public static final String MOST_TO_BUY = "s_most";

    // --- header names: the bar for going on the market -------------------------------------------
    public static final String DAYS = "b_days";
    public static final String DAYS_NEEDED = "b_days_needed";
    public static final String SALES = "b_sales";
    public static final String SALES_NEEDED = "b_sales_needed";
    public static final String CUSTOMERS = "b_customers";
    public static final String CUSTOMERS_NEEDED = "b_customers_needed";

    // --- header names: a running vote ------------------------------------------------------------
    /** 0 without a vote, else {@link #VOTE_OWNER}, {@link #VOTE_ISSUE} or {@link #VOTE_CLOSE}. */
    public static final String VOTE = "v_kind";
    /** Milliseconds a running vote has left; 0 for no vote. */
    public static final String VOTE_LEFT = "vote_left";
    /** Which vote it is; sent back with the answer. */
    public static final String VOTE_ID = "v_id";
    public static final String VOTE_YES = "v_yes";
    public static final String VOTE_NO = "v_no";
    /** The viewer's own vote: 0 not yet, 1 yes, 2 no. */
    public static final String VOTE_MINE = "v_mine";
    public static final String VOTE_SHARES = "v_shares";
    public static final String VOTE_PRICE = "v_price";

    public static final int VOTE_OWNER = 1;
    public static final int VOTE_ISSUE = 2;
    public static final int VOTE_CLOSE = 3;

    // --- row titles ------------------------------------------------------------------------------
    public static final String ROW_SELLERS = "gui.neroeconomy.hub.shares.row.sellers";
    public static final String ROW_BUYERS = "gui.neroeconomy.hub.shares.row.buyers";
    public static final String ROW_ORDER = "gui.neroeconomy.hub.shares.row.order";
    public static final List<String> KEYS = List.of(ROW_SELLERS, ROW_BUYERS, ROW_ORDER);

    /** Row flags: an order to buy, and one that cannot be filled at its price right now. */
    public static final int FLAG_BUY = HubPage.FLAG_A;
    public static final int FLAG_WAITING = HubPage.FLAG_B;

    private SharePages() { }

    /** One open order of the viewer or of the company itself. */
    public record OrderLine(long id, boolean buy, int shares, long price, long leftMillis, boolean waiting) { }

    public static List<OrderLine> orders(ShareViews.Own own, long now) {
        return own.orders().stream().map(one -> new OrderLine(one.id(), one.buy(), one.shares(), one.price(),
                Math.max(1L, one.endsAt() - now), one.waiting())).toList();
    }

    /** What everybody may know about a listed company. */
    public static void putFacts(Map<String, Long> out, ShareViews.Facts facts, boolean paused) {
        out.put(LISTED, 1L);
        out.put(PAUSED, paused ? 1L : 0L);
        out.put(LAST, facts.last());
        out.put(LOW, facts.low());
        out.put(HIGH, facts.high());
        out.put(WORTH, facts.worth());
        out.put(TOTAL, (long) facts.shares());
        out.put(FOR_SALE, facts.forSale());
        out.put(WANTED, facts.wanted());
        out.put(NEW, facts.newShares());
    }

    public static void putBar(Map<String, Long> out, ShareViews.Bar bar, int shares, boolean paused) {
        out.put(LISTED, 0L);
        out.put(PAUSED, paused ? 1L : 0L);
        out.put(TOTAL, (long) shares);
        out.put(DAYS, bar.days());
        out.put(DAYS_NEEDED, bar.daysNeeded());
        out.put(SALES, bar.sales());
        out.put(SALES_NEEDED, bar.salesNeeded());
        out.put(CUSTOMERS, (long) bar.customers());
        out.put(CUSTOMERS_NEEDED, (long) bar.customersNeeded());
    }

    /** The viewer's own side of a listed company. */
    public static void putOwn(Map<String, Long> out, ShareViews.Own own, long now) {
        out.put(HELD, (long) own.held());
        out.put(FREE, (long) own.free());
        out.put(FOUNDER, own.founder() ? 1L : 0L);
        out.put(LOCK_LEFT, own.lockedUntil() > now ? own.lockedUntil() - now : 0L);
        out.put(MOST_TO_BUY, (long) own.mostToBuy());
    }

    /** The hint for more shares than the viewer may buy and can sell. */
    public static final String TOO_MANY = "gui.neroeconomy.hub.invest.share_too_many";
    /** The hint for a purchase the viewer has not enough credits for. */
    public static final String TOO_DEAR = "gui.neroeconomy.hub.invest.share_too_dear";

    /** Why neither buying nor selling works for what a viewer typed: a lang key, or "" when one of them does. */
    public static String tradeProblem(long count, long total, long mostToBuy, long spendable, long freeToSell) {
        if (count < 1L || total < 1L || count <= freeToSell) return "";
        return count > mostToBuy ? TOO_MANY : total > spendable ? TOO_DEAR : "";
    }

    /** A running vote of any kind: what it asks and the count so far, never who voted or who it is about. */
    public static void putVote(Map<String, Long> out, CompanySection.VoteView vote, long now) {
        out.put(VOTE, vote == null ? 0L : kind(vote.kind()));
        out.put(VOTE_LEFT, vote == null ? 0L : Math.max(1L, vote.endsAt() - now));
        if (vote == null) return;
        out.put(VOTE_ID, vote.id());
        out.put(VOTE_YES, vote.yes());
        out.put(VOTE_NO, vote.no());
        out.put(VOTE_MINE, vote.mine() == null ? 0L : vote.mine() ? 1L : 2L);
        if (vote.kind() != Company.VoteKind.ISSUE) return;
        out.put(VOTE_SHARES, (long) vote.shares());
        out.put(VOTE_PRICE, vote.price());
    }

    private static long kind(Company.VoteKind kind) {
        return switch (kind) {
            case OWNER -> VOTE_OWNER;
            case ISSUE -> VOTE_ISSUE;
            case CLOSE -> VOTE_CLOSE;
        };
    }

    /** The id of an order's row: the same one for as long as the order stands. */
    static UUID orderId(UUID company, long order) {
        return UUID.nameUUIDFromBytes(("share-order|" + company + '|' + order).getBytes(StandardCharsets.UTF_8));
    }

    static void addOrders(List<HubPage.Row> rows, List<HubPages.RowRef> refs, UUID company, List<OrderLine> orders) {
        for (OrderLine one : orders) {
            UUID id = orderId(company, one.id());
            rows.add(new HubPage.Row(id, "", ROW_ORDER, List.of(),
                    new long[] { one.shares(), one.price(), one.leftMillis() },
                    (one.buy() ? FLAG_BUY : 0) | (one.waiting() ? FLAG_WAITING : 0)));
            refs.add(new HubPages.RowRef(HubPages.RowRef.Kind.SHARE_ORDER, id, Long.toString(one.id()), 0));
        }
    }

    /** The best offers of one side: a price and how many shares, nothing more. */
    static void addLevels(List<HubPage.Row> rows, List<HubPages.RowRef> refs, boolean buyers,
            List<ShareViews.Level> levels) {
        for (int index = 0; index < Math.min(LEVELS, levels.size()); index++) {
            UUID id = HubPages.lineId(buyers ? "share-buyers" : "share-sellers", "", 0, index);
            rows.add(new HubPage.Row(id, "", buyers ? ROW_BUYERS : ROW_SELLERS, List.of(),
                    new long[] { levels.get(index).price(), levels.get(index).shares() }, buyers ? FLAG_BUY : 0));
            refs.add(new HubPages.RowRef(HubPages.RowRef.Kind.DATA, id, "", 0));
        }
    }

    /** What {@code own} of {@code total} shares is in whole per cent; "less than one" counts as 0. */
    public static long percent(long own, long total) { return total <= 0L ? 0L : own * 100L / total; }
}
