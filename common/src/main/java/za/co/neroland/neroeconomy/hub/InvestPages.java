package za.co.neroland.neroeconomy.hub;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import za.co.neroland.neroeconomy.company.shares.ShareViews;

/**
 * The Invest tab's pages, from a plain view of the exchange as one viewer may see it: what can be
 * bought, the viewer's own portfolio (real or practice), the product they picked with its price
 * line, the last quote and the "what could happen in a week" outlook. Every number is the server's;
 * the client only draws them. Nothing here names a player. Pure Java.
 *
 * <p>Rows of the products view: a company or the index fund ({@link HubPages.RowRef.Kind#STOCK}),
 * or a Savings Bond term ({@link HubPages.RowRef.Kind#BOND_TERM}). Rows of the portfolio view: a
 * holding ({@link HubPages.RowRef.Kind#HOLDING}) or a Savings Bond held
 * ({@link HubPages.RowRef.Kind#BOND}).
 */
public final class InvestPages {
    /** Rows per page of each list. */
    public static final int PRODUCT_ROWS = 8;
    public static final int PORTFOLIO_ROWS = 6;
    public static final int COMPANY_ROWS = 6;
    /** At most this many recent points go into the chart; the rest of the series is the daily history. */
    public static final int CHART_RECENT = 48;
    public static final int CHART_DAILY = 30;

    // --- header names ------------------------------------------------------------------------
    public static final String PRACTICE = "practice";
    public static final String VIEW = "view";
    public static final String PLAY_BALANCE = "play_balance";
    public static final String CAN_RESET = "can_reset";
    public static final String EXCHANGE_ON = "exchange_on";
    public static final String PICKED = "picked";
    public static final String PICK_BOND = "pick_bond";
    public static final String PICK_INDEX = "pick_index";
    public static final String CHART_RECENT_COUNT = "chart_recent";
    public static final String CHART_SPLIT = "chart_split";
    public static final String CHART_HALTED = "chart_halted";
    public static final String Q_FOR = "q_for";
    public static final String Q_OK = "q_ok";
    public static final String Q_ASKED = "q_asked";
    public static final String Q_UNITS = "q_units";
    public static final String Q_UNIT = "q_unit";
    public static final String Q_TOTAL = "q_total";
    public static final String Q_FEE = "q_fee";
    public static final String Q_NET = "q_net";
    public static final String Q_COST = "q_cost";
    public static final String Q_GAIN = "q_gain";
    public static final String Q_PAYABLE = "q_payable";
    public static final String Q_FORFEIT = "q_forfeit";
    public static final String Q_LOSS = "q_loss";
    public static final String Q_SELLABLE = "q_sellable";
    public static final String Q_WAIT = "q_wait";
    public static final String Q_REDUCED = "q_reduced";
    public static final String O_SHOWN = "o_shown";
    public static final String O_BAD = "o_bad";
    public static final String O_TYPICAL = "o_typical";
    public static final String O_GOOD = "o_good";
    public static final String O_DAYS = "o_days";
    public static final String P_COST = "p_cost";
    public static final String P_VALUE = "p_value";
    public static final String P_DIFFERENCE = "p_diff";
    public static final String P_BONDS = "p_bonds";
    public static final String P_INVESTED = "p_invested";
    public static final String P_LIMIT = "p_limit";
    public static final String P_LAST_DIVIDEND = "p_last_div";
    public static final String P_DIVIDEND_PERCENT = "p_div_pct";
    public static final String P_DIVIDEND_SCALED = "p_div_scaled";
    /** Whether the players' companies have a page at all for this viewer, and how many are on it. */
    public static final String PLAYERS_ON = "players_on";
    public static final String PLAYERS = "players";
    /** The logo of the player company on screen, and the credits the viewer could pay with. */
    public static final String S_LOGO = "s_logo";
    public static final String S_SPENDABLE = "s_spendable";
    /** Header text: the player company's name. */
    public static final String S_NAME = "s_name";
    /** Header keys. */
    public static final String BANNER = "banner";
    public static final String PICK_NAME = "pick_name";
    public static final String PICK_RISK = "pick_risk";
    public static final String PICK_STATUS = "pick_status";
    public static final String Q_REASON = "q_reason";

    /** The banner every practice page carries, whatever else it shows. */
    public static final String PRACTICE_BANNER = "gui.neroeconomy.hub.invest.practice_banner";
    public static final String BOND_ROW = "gui.neroeconomy.hub.invest.bond_row";
    public static final String COMPANY_ROW = "gui.neroeconomy.hub.invest.company_row";
    public static final List<String> KEYS = List.of(PRACTICE_BANNER, BOND_ROW, COMPANY_ROW);

    /** Row flags. */
    public static final int FLAG_INDEX = HubPage.FLAG_A;
    public static final int FLAG_BOND = HubPage.FLAG_B;
    public static final int FLAG_STOPPED = HubPage.FLAG_C;
    public static final int FLAG_MATURED = HubPage.FLAG_D;
    /** A vote the viewer's shares count in and that they have not voted in yet. */
    public static final int FLAG_VOTE = HubPage.FLAG_A;

    private InvestPages() { }

    /**
     * A company or the index fund. Prices in hundredths of a credit.
     *
     * @param statusKey why it cannot be traded now; empty when it can
     */
    public record ProductLine(String id, String nameKey, String riskKey, String statusKey, boolean index,
            long askCents, long bidCents, int dayChangeBasisPoints, int dividendBasisPoints) { }

    /** A Savings Bond term on offer. @param rateBasisPoints the interest for the whole term */
    public record BondTermLine(String term, String nameKey, String riskKey, int days, int rateBasisPoints) { }

    /**
     * A holding. @param waitMillis how long until the next units may be sold; 0 when all may be
     * @param bidCents what one unit fetches now
     */
    public record HoldingLine(String stockId, String nameKey, String statusKey, long units, long cost, long value,
            long difference, long sellableUnits, long waitMillis, long bidCents) { }

    /** A Savings Bond held. @param leftMillis how long until it matures; 0 once it has */
    public record BondLine(UUID id, String nameKey, int days, long principal, long interest, long leftMillis,
            boolean matured) { }

    /**
     * The viewer's portfolio totals.
     *
     * @param dividendPercent what the last dividend day paid of what was due, for everyone
     * @param dividendScaled  whether that was less than all of it
     */
    public record Totals(long cost, long value, long difference, long bondPrincipal, long invested, long limit,
            long lastDividend, int dividendPercent, boolean dividendScaled) { }

    /** What was picked. @param bond a Savings Bond term rather than a share */
    public record Picked(String id, String nameKey, String riskKey, String statusKey, boolean bond, boolean index) { }

    /**
     * The price line of the picked product, in hundredths of a credit.
     *
     * @param splitDay index into {@code daily} of the day it last split; -1 for none in view
     */
    public record Chart(long[] recent, long[] daily, int splitDay, boolean halted) { }

    /**
     * The last quote: a purchase, a sale, or a Savings Bond.
     *
     * @param asked   the credits (purchase) or units (sale, 0 = all) the quote was for
     * @param reduced a sale the Reserve cannot pay the whole gain of today: it can only go ahead by
     *                accepting {@code payable}
     */
    public record Quote(HubAction action, boolean ok, String reasonKey, long asked, long units, long unitCents,
            long total, long fee, long net, long cost, long gain, long payable, long forfeit, long loss,
            long sellable, long waitMillis, boolean reduced) { }

    /** "What could happen in a week": what comes back, in credits, from the stake. */
    public record Outlook(long bad, long typical, long good, int days) { }

    /** A player company on the stock market. @param held the viewer's own shares @param vote it waits for their vote */
    public record CompanyLine(UUID company, String name, int logo, long last, long worth, int held, boolean vote) { }

    /**
     * The player company on screen.
     *
     * @param facts   the header numbers of {@link SharePages}
     * @param sellers the cheapest offers, added up by price
     * @param buyers  the highest bids, added up by price
     * @param orders  the viewer's own open orders
     */
    public record CompanyTrade(UUID company, String name, int logo, long spendable, Map<String, Long> facts,
            List<ShareViews.Level> sellers, List<ShareViews.Level> buyers, List<SharePages.OrderLine> orders) { }

    /**
     * The players' companies as one viewer may see them.
     *
     * @param on    whether they are shown at all: always while going on the market is allowed, and otherwise only
     *              to somebody who still holds shares or has an open order
     * @param count how many there are
     * @param lines all of them, but only for the page that lists them
     * @param trade the company picked; null for none
     */
    public record Players(boolean on, int count, List<CompanyLine> lines, CompanyTrade trade) {
        public static final Players NONE = new Players(false, 0, List.of(), null);
        public Players { lines = lines == null ? List.of() : List.copyOf(lines); }
        public Players(boolean on, List<CompanyLine> lines, CompanyTrade trade) { this(on, lines.size(), lines, trade); }
    }

    /** Everything one Invest page is built from. Nothing in it names a player. */
    public record InvestView(boolean practice, HubAction.InvestView view, boolean exchangeOn,
            List<ProductLine> products, List<BondTermLine> bondTerms, List<HoldingLine> holdings,
            List<BondLine> bonds, Totals totals, long playBalance, boolean canReset, Picked picked, Chart chart,
            Quote quote, Outlook outlook, Players companies) {
        public InvestView(boolean practice, HubAction.InvestView view, boolean exchangeOn,
                List<ProductLine> products, List<BondTermLine> bondTerms, List<HoldingLine> holdings,
                List<BondLine> bonds, Totals totals, long playBalance, boolean canReset, Picked picked, Chart chart,
                Quote quote, Outlook outlook) {
            this(practice, view, exchangeOn, products, bondTerms, holdings, bonds, totals, playBalance, canReset, picked,
                    chart, quote, outlook, Players.NONE);
        }

        public InvestView {
            companies = companies == null ? Players.NONE : companies;
            products = products == null ? List.of() : List.copyOf(products);
            bondTerms = bondTerms == null ? List.of() : List.copyOf(bondTerms);
            holdings = holdings == null ? List.of() : List.copyOf(holdings);
            bonds = bonds == null ? List.of() : List.copyOf(bonds);
        }
    }

    /** The row id of a product, bond term or holding: stable for the same thing. */
    public static UUID productId(String kind, String id) {
        return HubPages.lineId(kind, id == null ? "" : id, 0, 0);
    }

    public static HubPages.Built build(InvestView view, long requestedPage) {
        if (view.view() == HubAction.InvestView.COMPANIES || view.view() == HubAction.InvestView.COMPANY)
            return players(view.view(), view.companies(), requestedPage);
        List<HubPage.Row> rows = new ArrayList<>();
        Map<UUID, HubPages.RowRef> refs = new LinkedHashMap<>();
        int pages;
        int page;
        if (view.view() == HubAction.InvestView.PORTFOLIO) {
            int total = view.holdings().size() + view.bonds().size();
            pages = HubPage.pages(total, PORTFOLIO_ROWS);
            page = HubPage.clampPage(requestedPage, pages);
            int from = page * PORTFOLIO_ROWS;
            for (int index = from; index < Math.min(total, from + PORTFOLIO_ROWS); index++) {
                if (index < view.holdings().size()) {
                    HoldingLine line = view.holdings().get(index);
                    UUID id = productId("holding", line.stockId());
                    List<String> args = new ArrayList<>();
                    args.add(line.statusKey());
                    rows.add(new HubPage.Row(id, "", line.nameKey(), args, new long[] { line.units(), line.cost(),
                            line.value(), line.difference(), line.sellableUnits(), line.waitMillis() },
                            line.statusKey().isEmpty() ? 0 : FLAG_STOPPED));
                    refs.put(id, new HubPages.RowRef(HubPages.RowRef.Kind.HOLDING, null, line.stockId(), 0));
                } else {
                    BondLine line = view.bonds().get(index - view.holdings().size());
                    rows.add(new HubPage.Row(line.id(), "", line.nameKey(), List.of(), new long[] { line.principal(),
                            line.interest(), line.leftMillis(), line.days() },
                            FLAG_BOND | (line.matured() ? FLAG_MATURED : 0)));
                    refs.put(line.id(), new HubPages.RowRef(HubPages.RowRef.Kind.BOND, line.id(), "", 0));
                }
            }
        } else {
            int total = view.products().size() + view.bondTerms().size();
            pages = HubPage.pages(total, PRODUCT_ROWS);
            page = HubPage.clampPage(requestedPage, pages);
            int from = page * PRODUCT_ROWS;
            for (int index = from; index < Math.min(total, from + PRODUCT_ROWS); index++) {
                if (index < view.products().size()) {
                    ProductLine line = view.products().get(index);
                    UUID id = productId("stock", line.id());
                    rows.add(new HubPage.Row(id, "", line.nameKey(), List.of(line.riskKey(), line.statusKey()),
                            new long[] { line.askCents(), line.bidCents(), Math.max(0L, line.askCents() - line.bidCents()),
                                    line.dayChangeBasisPoints(), line.dividendBasisPoints() },
                            (line.index() ? FLAG_INDEX : 0) | (line.statusKey().isEmpty() ? 0 : FLAG_STOPPED)));
                    refs.put(id, new HubPages.RowRef(HubPages.RowRef.Kind.STOCK, null, line.id(), 0));
                } else {
                    BondTermLine line = view.bondTerms().get(index - view.products().size());
                    UUID id = productId("bond", line.term());
                    rows.add(new HubPage.Row(id, "", line.nameKey(), List.of(line.riskKey()),
                            new long[] { line.rateBasisPoints(), line.days() }, FLAG_BOND));
                    refs.put(id, new HubPages.RowRef(HubPages.RowRef.Kind.BOND_TERM, null, line.term(), 0));
                }
            }
        }

        Map<String, Long> numbers = new LinkedHashMap<>();
        Map<String, String> keys = new LinkedHashMap<>();
        numbers.put(PRACTICE, view.practice() ? 1L : 0L);
        if (view.practice()) keys.put(BANNER, PRACTICE_BANNER);
        numbers.put(VIEW, (long) view.view().ordinal());
        numbers.put(EXCHANGE_ON, view.exchangeOn() ? 1L : 0L);
        numbers.put(PLAY_BALANCE, view.practice() ? view.playBalance() : 0L);
        numbers.put(CAN_RESET, view.practice() && view.canReset() ? 1L : 0L);
        numbers.put(PLAYERS_ON, view.companies().on() ? 1L : 0L);
        numbers.put(PLAYERS, (long) view.companies().count());
        long[] series = null;
        if (view.view() == HubAction.InvestView.PORTFOLIO) {
            Totals totals = view.totals();
            if (totals != null) {
                numbers.put(P_COST, totals.cost());
                numbers.put(P_VALUE, totals.value());
                numbers.put(P_DIFFERENCE, totals.difference());
                numbers.put(P_BONDS, totals.bondPrincipal());
                numbers.put(P_INVESTED, totals.invested());
                numbers.put(P_LIMIT, totals.limit());
                numbers.put(P_LAST_DIVIDEND, totals.lastDividend());
                numbers.put(P_DIVIDEND_PERCENT, (long) totals.dividendPercent());
                numbers.put(P_DIVIDEND_SCALED, totals.dividendScaled() ? 1L : 0L);
            }
        } else {
            Picked picked = view.picked();
            numbers.put(PICKED, picked == null ? 0L : 1L);
            if (picked != null) {
                numbers.put(PICK_BOND, picked.bond() ? 1L : 0L);
                numbers.put(PICK_INDEX, picked.index() ? 1L : 0L);
                keys.put(PICK_NAME, picked.nameKey());
                keys.put(PICK_RISK, picked.riskKey());
                if (!picked.statusKey().isEmpty()) keys.put(PICK_STATUS, picked.statusKey());
            }
            Chart chart = view.chart();
            if (picked != null && chart != null) {
                long[] recent = thin(chart.recent(), CHART_RECENT);
                long[] daily = thin(chart.daily(), CHART_DAILY);
                series = new long[recent.length + daily.length];
                System.arraycopy(recent, 0, series, 0, recent.length);
                System.arraycopy(daily, 0, series, recent.length, daily.length);
                numbers.put(CHART_RECENT_COUNT, (long) recent.length);
                int shift = chart.daily().length - daily.length;
                int split = chart.splitDay() - shift;
                numbers.put(CHART_SPLIT, split >= 0 && split < daily.length ? split : -1L);
                numbers.put(CHART_HALTED, chart.halted() ? 1L : 0L);
            }
            Outlook outlook = view.outlook();
            numbers.put(O_SHOWN, outlook == null ? 0L : 1L);
            if (outlook != null) {
                numbers.put(O_BAD, outlook.bad());
                numbers.put(O_TYPICAL, outlook.typical());
                numbers.put(O_GOOD, outlook.good());
                numbers.put(O_DAYS, (long) outlook.days());
            }
        }
        putQuote(view.quote(), numbers, keys);
        HubPage built = new HubPage(0, 0, HubTab.INVEST, page, pages, rows, numbers, keys, series);
        return new HubPages.Built(built, refs);
    }

    /** The list of players' companies, or the one picked. Real credits only: practice never reaches these. */
    private static HubPages.Built players(HubAction.InvestView wanted, Players players, long requestedPage) {
        CompanyTrade trade = wanted == HubAction.InvestView.COMPANY ? players.trade() : null;
        List<HubPage.Row> rows = new ArrayList<>();
        List<HubPages.RowRef> refs = new ArrayList<>();
        Map<String, Long> numbers = new LinkedHashMap<>();
        Map<String, String> keys = new LinkedHashMap<>();
        numbers.put(PRACTICE, 0L);
        numbers.put(VIEW, (long) (trade == null ? HubAction.InvestView.COMPANIES : wanted).ordinal());
        numbers.put(PLAYERS_ON, players.on() ? 1L : 0L);
        numbers.put(PLAYERS, (long) players.count());
        int perPage = COMPANY_ROWS;
        if (trade == null) {
            for (CompanyLine line : players.lines()) {
                rows.add(new HubPage.Row(line.company(), "", COMPANY_ROW, List.of(line.name()),
                        new long[] { line.logo(), line.last(), line.worth(), line.held() }, line.vote() ? FLAG_VOTE : 0));
                refs.add(new HubPages.RowRef(HubPages.RowRef.Kind.SHARE_COMPANY, line.company(),
                        line.company().toString(), 0));
            }
        } else {
            // Six offers and at most five orders: always one page.
            perPage = HubPage.MAX_ROWS;
            keys.put(S_NAME, trade.name());
            numbers.put(S_LOGO, (long) trade.logo());
            numbers.put(S_SPENDABLE, trade.spendable());
            numbers.putAll(trade.facts());
            SharePages.addLevels(rows, refs, false, trade.sellers());
            SharePages.addLevels(rows, refs, true, trade.buyers());
            SharePages.addOrders(rows, refs, trade.company(), trade.orders());
        }
        int pages = HubPage.pages(rows.size(), perPage);
        int page = HubPage.clampPage(requestedPage, pages);
        int from = Math.min(rows.size(), page * perPage);
        int to = Math.min(rows.size(), from + perPage);
        Map<UUID, HubPages.RowRef> shown = new LinkedHashMap<>();
        for (int index = from; index < to; index++) shown.put(rows.get(index).id(), refs.get(index));
        return new HubPages.Built(new HubPage(0, 0, HubTab.INVEST, page, pages, rows.subList(from, to), numbers, keys,
                null), shown);
    }

    private static void putQuote(Quote quote, Map<String, Long> numbers, Map<String, String> keys) {
        if (quote == null || quote.action() == null) return;
        numbers.put(Q_FOR, (long) quote.action().ordinal());
        numbers.put(Q_OK, quote.ok() ? 1L : 0L);
        numbers.put(Q_ASKED, quote.asked());
        numbers.put(Q_UNITS, quote.units());
        numbers.put(Q_UNIT, quote.unitCents());
        numbers.put(Q_TOTAL, quote.total());
        numbers.put(Q_FEE, quote.fee());
        numbers.put(Q_NET, quote.net());
        numbers.put(Q_COST, quote.cost());
        numbers.put(Q_GAIN, quote.gain());
        numbers.put(Q_PAYABLE, quote.payable());
        numbers.put(Q_FORFEIT, quote.forfeit());
        numbers.put(Q_LOSS, quote.loss());
        numbers.put(Q_SELLABLE, quote.sellable());
        numbers.put(Q_WAIT, quote.waitMillis());
        numbers.put(Q_REDUCED, quote.reduced() ? 1L : 0L);
        if (quote.reasonKey() != null && !quote.reasonKey().isEmpty()) keys.put(Q_REASON, quote.reasonKey());
    }

    /**
     * The last {@code max} points of a series, thinned evenly when it holds more: the newest point
     * is always kept, so the line ends at the price shown beside it.
     */
    public static long[] thin(long[] all, int max) {
        if (all == null || all.length == 0 || max <= 0) return new long[0];
        if (all.length <= max) return all.clone();
        long[] out = new long[max];
        for (int index = 0; index < max; index++) {
            long at = (long) (all.length - 1) * index / (max - 1);
            out[index] = all[(int) at];
        }
        return out;
    }

    /** The index into a daily history of {@code day}, counting the newest entry as {@code today}; -1 if outside. */
    public static int dayIndex(int dailyLength, long today, long day) {
        if (dailyLength <= 0 || day < 0L || day > today) return -1;
        long index = dailyLength - 1L - (today - day);
        return index < 0L ? -1 : (int) index;
    }
}
