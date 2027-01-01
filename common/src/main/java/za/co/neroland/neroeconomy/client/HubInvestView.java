package za.co.neroland.neroeconomy.client;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import za.co.neroland.neroeconomy.exchange.PriceText;
import za.co.neroland.neroeconomy.hub.HubAction;
import za.co.neroland.neroeconomy.hub.HubPage;
import za.co.neroland.neroeconomy.hub.InvestPages;
import za.co.neroland.neroeconomy.hub.SharePages;

/**
 * The Invest tab. By default three steps — <b>Pick → How much → Confirm</b> — with plain risk
 * labels and the "what could happen in a week" strip; "Advanced" adds units, ask and bid, spread,
 * fee, sellable units and the earliest sell time. "My investments" lists the portfolio with one-tap
 * Sell (a reduced gain is its own confirm with the exact numbers) and cashing in Savings Bonds.
 * "Practice" switches to play credits under a banner that never goes away while it is on. Every
 * number is the server's; this view only draws it.
 *
 * <pre>
 *   20   Invest (8, 46) | My investments (56, 76) | Practice (134, 56) | Advanced (192, 56), all 14 high
 *   36   the practice banner (play credits and Reset at the right), or the exchange's state
 *   PICK      50: eight rows of 12px | 150: page buttons, page text | How much? (184, 150, 64x14)
 *             166..206: the picked product's price line
 *   AMOUNT    50: the product and its risk | 76..112: the price line | 118: credits box, See what I get,
 *             Back | 138, 148: the quote | 160..180: the week strip | 186: the confirm line | 202: Confirm
 *   PORTFOLIO 50, 60, 70: totals and dividend | 82: six rows of 16px | 182: page buttons | Sell or Cash in
 *             (150, 182, 98x14) | 200, 210: the confirm lines
 *   COMPANIES 37: the warning | 68: six rows of 18px | 180: page buttons | Open (150, 180, 98x14)
 *   COMPANY   36: logo, name, Back | 48: last price and worth | 59..87: the best offers on both sides
 *             99, 109: the viewer's shares | 120: shares, price, Buy, Sell | 137: limits or the confirm
 *             156: a running vote with Yes and No | the viewer's orders | Cancel order
 * </pre>
 */
final class HubInvestView extends HubSharesTab {
    private enum Step { PICK, AMOUNT }

    private static final int CHART_LINE = 0xFF38E6A1;
    private static final int CHART_BACK = 0x40000000;
    private static final int BANNER = 0xC0A0302A;
    private static final String I = "gui.neroeconomy.hub.invest.";
    /** The most open orders a player has for one company. */
    private static final int ORDERS = 5;

    private Step step = Step.PICK;
    private boolean advanced;
    private EditBox credits;
    private Button quoteButton;
    private Button confirmButton;
    private Button sellButton;
    private EditBox shares;
    private EditBox price;
    private Button openButton;
    private Button buyShares;
    private Button sellShares;
    private Button cancelOrder;
    /** The credits a quote was asked for; the page's quote only counts while this still matches. */
    private long quotedCredits = -1L;
    /** Whether the reduced-gain confirm is showing for the selected holding. */
    private boolean sellAsked;

    HubInvestView(EconomyHubScreen screen, HubIntents intents, HubPage page) {
        super(screen, intents, page);
        this.listX = 8;
        this.listW = 240;
        layout();
    }

    private boolean practice() { return header(InvestPages.PRACTICE) == 1L; }

    private boolean viewing(HubAction.InvestView view) { return header(InvestPages.VIEW) == view.ordinal(); }

    /** The list of players' companies, or one of them. */
    private boolean players() { return companies() || company(); }

    private boolean companies() { return viewing(HubAction.InvestView.COMPANIES); }

    private boolean company() { return viewing(HubAction.InvestView.COMPANY); }

    private boolean portfolio() { return header(InvestPages.VIEW) == HubAction.InvestView.PORTFOLIO.ordinal(); }

    private void layout() {
        this.listW = company() ? 182 : 240;
        if (companies()) {
            this.listY = 68;
            this.rowH = 18;
            this.visibleRows = InvestPages.COMPANY_ROWS;
        } else if (company()) {
            this.listY = voting() ? 177 : 167;
            this.rowH = voting() ? 9 : 11;
            this.visibleRows = ORDERS;
        } else if (portfolio()) {
            this.listY = 82;
            this.rowH = 16;
            this.visibleRows = InvestPages.PORTFOLIO_ROWS;
        } else {
            this.listY = 50;
            this.rowH = 12;
            this.visibleRows = this.step == Step.PICK ? InvestPages.PRODUCT_ROWS : 0;
        }
    }

    /** What decides which widgets there are; the same shape keeps the boxes and what is typed in them. */
    private String shape() {
        return header(InvestPages.VIEW) + "|" + practice() + "|" + this.page.key(InvestPages.S_NAME) + "|" + header(InvestPages.PLAYERS_ON)
                + "|" + header(SharePages.VOTE) + "|" + header(SharePages.VOTE_MINE) + "|" + header(SharePages.PAUSED)
                + "|" + (header(SharePages.HELD) > 0L);
    }

    @Override
    protected List<HubPage.Row> listRows() {
        return company() ? super.listRows().stream().filter(HubSharesTab::order).toList() : super.listRows();
    }

    @Override
    void accept(HubPage next) {
        String before = shape();
        super.accept(next);
        if (!before.equals(shape())) {
            this.step = Step.PICK;
            this.selected = null;
            this.sellAsked = false;
            disarm();
            layout();
            this.screen.rebuild();
        }
    }

    @Override
    void init() {
        layout();
        Button products = this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.products"),
                "gui.neroeconomy.hub.invest.products.tooltip", 8, 20, 36, 14,
                () -> this.intents.send(HubAction.INVEST_VIEW, null, HubAction.InvestView.PRODUCTS.ordinal(), 0L, ""));
        products.active = portfolio() || players();
        Button mine = this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.portfolio"),
                "gui.neroeconomy.hub.invest.portfolio.tooltip", 46, 20, 62, 14,
                () -> this.intents.send(HubAction.INVEST_VIEW, null, HubAction.InvestView.PORTFOLIO.ordinal(), 0L, ""));
        mine.active = !portfolio();
        this.screen.button(Component.translatable(practice() ? "gui.neroeconomy.hub.invest.practice.on"
                : "gui.neroeconomy.hub.invest.practice.off"), "gui.neroeconomy.hub.invest.practice.tooltip", 110, 20, 70,
                14, () -> this.intents.send(HubAction.INVEST_PRACTICE, null, practice() ? 0L : 1L, 0L, ""));
        this.screen.button(Component.translatable(this.advanced ? "gui.neroeconomy.hub.invest.advanced.on"
                : "gui.neroeconomy.hub.invest.advanced.off"), "gui.neroeconomy.hub.invest.advanced.tooltip", 182, 20, 66,
                14, () -> {
                    this.advanced = !this.advanced;
                    this.screen.rebuild();
                });
        if (practice()) {
            Button reset = this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.reset"),
                    "gui.neroeconomy.hub.invest.reset.tooltip", 200, 35, 46, 12,
                    () -> press("reset", () -> this.intents.send(HubAction.INVEST_RESET, null, 0L, 0L, "")));
            reset.active = header(InvestPages.CAN_RESET) == 1L;
        }
        this.quoteButton = null;
        this.confirmButton = null;
        this.sellButton = null;
        this.openButton = null;
        this.buyShares = null;
        this.sellShares = null;
        this.cancelOrder = null;
        if (companies()) {
            initCompanies();
            return;
        }
        if (company()) {
            initCompany();
            return;
        }
        if (portfolio()) {
            pageButtons(8, 182);
            this.sellButton = this.screen.button(Component.empty(), "gui.neroeconomy.hub.invest.sell.tooltip", 150, 182,
                    98, 14, this::sellOrCashIn);
            return;
        }
        if (this.step == Step.PICK) {
            pageButtons(8, 150);
            if (header(InvestPages.PLAYERS_ON) == 1L && !practice())
                this.screen.button(Component.translatable(I + "players_open", header(InvestPages.PLAYERS)),
                        I + "players_open.tooltip", 148, 35, 100, 13, () -> view(HubAction.InvestView.COMPANIES));
            this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.next"),
                    "gui.neroeconomy.hub.invest.next.tooltip", 184, 150, 64, 14, () -> {
                        if (header(InvestPages.PICKED) != 1L || selectedRow() == null) return;
                        this.step = Step.AMOUNT;
                        this.quotedCredits = -1L;
                        disarm();
                        layout();
                        this.screen.rebuild();
                    });
            return;
        }
        this.credits = this.screen.box(this.credits, "gui.neroeconomy.hub.invest.credits", 8, 118, 70, 13);
        this.quoteButton = this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.quote"),
                "gui.neroeconomy.hub.invest.quote.tooltip", 82, 118, 96, 14, this::quote);
        this.screen.button(Component.translatable("gui.neroeconomy.hub.invest.back"),
                "gui.neroeconomy.hub.invest.back.tooltip", 182, 118, 66, 14, () -> {
                    this.step = Step.PICK;
                    disarm();
                    layout();
                    this.screen.rebuild();
                });
        this.confirmButton = this.screen.button(Component.empty(), "gui.neroeconomy.hub.invest.confirm.tooltip", 8, 202,
                120, 14, this::confirm);
    }

    @Override
    protected void onSelect() {
        HubPage.Row row = selectedRow();
        this.sellAsked = false;
        // Picking a product asks the server for its price line; picking a holding asks for nothing yet.
        if (row != null && !portfolio() && !players()) this.intents.send(HubAction.INVEST_PICK, row.id(), 0L, 0L, "");
    }

    // --- the steps ---------------------------------------------------------------------------

    private boolean quoteFor(HubAction action) {
        return this.page.number(InvestPages.Q_FOR, -1L) == action.ordinal();
    }

    /** Whether the page's quote is for exactly the credits typed now. */
    private boolean quoteShown() {
        return quoteFor(HubAction.INVEST_QUOTE) && this.quotedCredits > 0L
                && this.quotedCredits == number(this.credits) && header(InvestPages.Q_ASKED) == this.quotedCredits;
    }

    private boolean quoteOk() { return quoteShown() && header(InvestPages.Q_OK) == 1L; }

    private void quote() {
        long amount = number(this.credits);
        if (amount <= 0L) return;
        this.quotedCredits = amount;
        disarm();
        this.intents.send(HubAction.INVEST_QUOTE, null, amount, 0L, "");
    }

    private void confirm() {
        if (!quoteOk()) return;
        long amount = this.quotedCredits;
        press("buy|" + amount, () -> {
            this.intents.send(HubAction.INVEST_BUY, null, amount, 0L, "");
            this.quotedCredits = -1L;
        });
    }

    // --- the portfolio -----------------------------------------------------------------------

    private boolean sellQuoteShown(HubPage.Row row) {
        return row != null && this.sellAsked && quoteFor(HubAction.INVEST_SELL_QUOTE) && header(InvestPages.Q_ASKED) == 0L;
    }

    private boolean reduced() { return header(InvestPages.Q_REDUCED) == 1L; }

    private void sellOrCashIn() {
        HubPage.Row row = selectedRow();
        if (row == null) return;
        if (row.flag(InvestPages.FLAG_BOND)) {
            press("redeem|" + row.id(), () -> this.intents.send(HubAction.INVEST_REDEEM, row.id(), 0L, 0L, ""));
            return;
        }
        if (!sellQuoteShown(row)) {
            // The first tap asks the server what selling all of it comes to; the confirm follows.
            this.sellAsked = true;
            disarm();
            this.intents.send(HubAction.INVEST_SELL_QUOTE, row.id(), 0L, 0L, "");
            return;
        }
        if (header(InvestPages.Q_OK) != 1L) return;
        long accepted = reduced() ? header(InvestPages.Q_PAYABLE) : -1L;
        press("sell|" + row.id() + "|" + accepted, () -> {
            this.intents.send(HubAction.INVEST_SELL, row.id(), 0L, accepted, "");
            this.sellAsked = false;
        });
    }

    // --- the players' companies --------------------------------------------------------------

    private void view(HubAction.InvestView next) { this.intents.send(HubAction.INVEST_VIEW, null, next.ordinal(), 0L, ""); }

    private void initCompanies() {
        pageButtons(8, 180);
        this.openButton = this.screen.button(Component.translatable(I + "open"), I + "open.tooltip", 150, 180, 98, 14,
                () -> {
                    HubPage.Row row = selectedRow();
                    if (row != null) this.intents.send(HubAction.INVEST_SHARE_PICK, row.id(), 0L, 0L, "");
                });
    }

    private void initCompany() {
        this.screen.button(Component.translatable(I + "back"), I + "players_back.tooltip", 200, 34, 48, 12,
                () -> view(HubAction.InvestView.COMPANIES));
        this.shares = this.screen.box(this.shares, I + "share_count", 8, 120, 58, 7);
        this.price = this.screen.box(this.price, I + "share_price", 70, 120, 58, 10);
        this.buyShares = this.screen.button(Component.empty(), I + "share_buy.tooltip", 132, 120, 56, 14,
                () -> trade("buy", HubAction.INVEST_SHARE_BUY));
        this.sellShares = this.screen.button(Component.empty(), I + "share_sell.tooltip", 192, 120, 56, 14,
                () -> trade("sell", HubAction.INVEST_SHARE_SELL));
        if (voting() && header(SharePages.HELD) > 0L) voteButtons(HubAction.INVEST_SHARE_VOTE, 156);
        this.cancelOrder = this.screen.button(Component.translatable(I + "share_cancel"), I + "share_cancel.tooltip", 194,
                this.listY, 54, 14, () -> {
                    HubPage.Row row = selectedRow();
                    if (order(row)) this.intents.send(HubAction.INVEST_SHARE_CANCEL, row.id(), 0L, 0L, "");
                });
    }

    private String tradeKey(String side) { return side + "-shares|" + number(this.shares) + "|" + number(this.price); }

    private void trade(String side, HubAction action) {
        long count = number(this.shares);
        long each = number(this.price);
        if (total(this.shares, this.price) > 0L)
            press(tradeKey(side), () -> {
                this.intents.send(action, null, count, each, "");
                this.shares.setValue("");
            });
    }

    private void tickPlayers() {
        if (this.openButton != null) this.openButton.active = selectedRow() != null;
        if (this.buyShares == null) return;
        this.cancelOrder.active = order(selectedRow());
        if (!this.armedFor.isEmpty() && !armed(tradeKey("buy")) && !armed(tradeKey("sell"))) disarm();
        long total = total(this.shares, this.price);
        long each = number(this.price);
        boolean open = total > 0L && header(SharePages.PAUSED) != 1L && each >= header(SharePages.LOW)
                && each <= header(SharePages.HIGH);
        long count = number(this.shares);
        this.buyShares.active = open && count <= header(SharePages.MOST_TO_BUY)
                && total <= header(InvestPages.S_SPENDABLE);
        this.sellShares.active = open && count <= header(SharePages.FREE) && header(SharePages.LOCK_LEFT) == 0L;
        label(this.buyShares, I + "share_buy", armed(tradeKey("buy")));
        label(this.sellShares, I + "share_sell", armed(tradeKey("sell")));
    }

    private void drawCompanies(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        s.wrapped(g, Component.translatable(I + "players_note"), 8, 37, 240, EconomyHubScreen.WARNING);
        drawRows(g, I + "players_none", (row, top) -> {
            picture(g, row.num(0), 12, top + 1, 2);
            Component last = Component.translatable(I + "each", String.valueOf(row.num(1)));
            s.textRight(g, last, 246, top + 1, TexturedContainerScreen.CREDIT);
            s.text(g, named(row.arg(0)), 32, top + 1, 208 - s.width(last), row.id().equals(this.selected)
                    ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE);
            boolean vote = row.flag(InvestPages.FLAG_VOTE);
            Component right = vote ? Component.translatable(I + "players_vote") : row.num(3) > 0L
                    ? Component.translatable(I + "players_held", row.num(3)) : Component.empty();
            s.textRight(g, right, 246, top + 9, vote ? EconomyHubScreen.WARNING : TexturedContainerScreen.TITLE);
            s.text(g, Component.translatable(I + "players_worth", row.num(2)), 32, top + 9, 208 - s.width(right),
                    TexturedContainerScreen.SUBTLE);
        });
        drawPageText(g, 54, 183);
    }

    private void drawCompany(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        picture(g, header(InvestPages.S_LOGO), 8, 37, 2);
        s.text(g, named(this.page.key(InvestPages.S_NAME)), 28, 37, 168, TexturedContainerScreen.TITLE);
        readout(g, S + "last", Component.literal(String.valueOf(header(SharePages.LAST))), 28, 48, 96, TexturedContainerScreen.CREDIT);
        readout(g, S + "worth", Component.literal(String.valueOf(header(SharePages.WORTH))), 132, 48, 116, TexturedContainerScreen.CREDIT);
        drawLevels(g, SharePages.ROW_SELLERS, S + "for_sale", header(SharePages.FOR_SALE), 8);
        drawLevels(g, SharePages.ROW_BUYERS, S + "wanted", header(SharePages.WANTED), 132);
        long held = header(SharePages.HELD);
        long all = header(SharePages.TOTAL);
        // A founder may hold any number, so there is no most to name.
        if (header(SharePages.FOUNDER) == 1L)
            s.text(g, Component.translatable(I + "share_held_founder", held, all, SharePages.percent(held, all)), 8, 99,
                    240, TexturedContainerScreen.TITLE);
        else s.text(g, Component.translatable(I + "share_held", held, all, SharePages.percent(held, all),
                header(SharePages.MOST_TO_BUY)), 8, 99, 240, TexturedContainerScreen.TITLE);
        long lock = header(SharePages.LOCK_LEFT);
        s.text(g, lock > 0L ? Component.translatable(I + "share_locked", timeLeft(lock))
                : Component.translatable(I + "share_free", header(SharePages.FREE)), 8, 109, 240, lock > 0L
                        ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
        drawTrade(g);
        if (voting()) drawVote(g, Component.empty(), 8, 156, 172);
        else s.text(g, Component.translatable(I + "share_orders"), 8, 157, 182, TexturedContainerScreen.TITLE);
        drawRows(g, I + "share_orders_none", (row, top) -> drawOrder(g, row, this.rowH < 11 ? top - 1 : top, this.listW));
    }

    /** One side of the market: how many shares in all, then the best prices. Nobody's name is known here. */
    private void drawLevels(GuiGraphicsExtractor g, String rowTitle, String key, long all, int x) {
        EconomyHubScreen s = this.screen;
        readout(g, key, Component.literal(String.valueOf(all)), x, 59, 116, TexturedContainerScreen.TITLE);
        int y = 69;
        for (HubPage.Row row : this.page.rows()) {
            if (!rowTitle.equals(row.title())) continue;
            s.text(g, Component.translatable(I + "share_level", row.num(1), row.num(0)), x + 6, y, 110,
                    TexturedContainerScreen.CREDIT);
            y += 9;
        }
        if (y == 69) s.text(g, Component.translatable(I + "share_level_none"), x + 6, y, 110, TexturedContainerScreen.SUBTLE);
    }

    private void drawTrade(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        long count = number(this.shares);
        long each = number(this.price);
        long total = total(this.shares, this.price);
        boolean buying = armed(tradeKey("buy"));
        long free = header(SharePages.LOCK_LEFT) > 0L ? 0L : header(SharePages.FREE);
        long spendable = header(InvestPages.S_SPENDABLE);
        String problem = SharePages.tradeProblem(count, total, header(SharePages.MOST_TO_BUY), spendable, free);
        Component line;
        int colour = TexturedContainerScreen.SUBTLE;
        if (header(SharePages.PAUSED) == 1L) {
            line = Component.translatable(I + "share_closed");
            colour = EconomyHubScreen.WARNING;
        } else if (buying || armed(tradeKey("sell"))) {
            line = Component.translatable(I + (buying ? "share_buy_confirm" : "share_sell_confirm"), count, each, total);
            colour = EconomyHubScreen.WARNING;
        } else if (total > 0L && (each < header(SharePages.LOW) || each > header(SharePages.HIGH))) {
            line = Component.translatable(I + "share_outside", header(SharePages.LOW), header(SharePages.HIGH));
            colour = EconomyHubScreen.WARNING;
        } else if (!problem.isEmpty()) {
            line = problem.equals(SharePages.TOO_DEAR) ? Component.translatable(problem, total, spendable)
                    : Component.translatable(problem, header(SharePages.MOST_TO_BUY), free);
            colour = EconomyHubScreen.WARNING;
        } else line = Component.translatable(I + "share_limits", header(SharePages.LOW), header(SharePages.HIGH));
        s.wrapped(g, line, 8, 137, 240, colour);
    }

    private Component companyTooltip(int x, int y) {
        Component vote = voteTooltip(Component.empty(), x, y);
        if (vote != null) return vote;
        if (y >= 48 && y < 58 && x >= 28) return Component.translatable(S + (x < 128 ? "last" : "worth") + ".tooltip");
        if (y >= 59 && y < 97) return Component.translatable(S + (x < 128 ? "for_sale" : "wanted") + ".tooltip");
        if (y >= 99 && y < 108) return Component.translatable(I + "share_held.tooltip");
        if (y >= 109 && y < 118) return Component.translatable(header(SharePages.LOCK_LEFT) > 0L
                ? I + "share_locked.tooltip" : I + "share_free.tooltip");
        return null;
    }

    @Override
    void tick() {
        tickPlayers();
        if (this.confirmButton != null) {
            if (armed("buy|" + this.quotedCredits) && !quoteOk()) disarm();
            this.confirmButton.active = quoteOk();
            label(this.confirmButton, "gui.neroeconomy.hub.invest.confirm", armed("buy|" + this.quotedCredits));
        }
        if (this.quoteButton != null) this.quoteButton.active = number(this.credits) > 0L;
        if (this.sellButton != null) {
            HubPage.Row row = selectedRow();
            if (row == null) {
                this.sellButton.active = false;
                this.sellButton.setMessage(Component.translatable("gui.neroeconomy.hub.invest.sell"));
            } else if (row.flag(InvestPages.FLAG_BOND)) {
                this.sellButton.active = true;
                label(this.sellButton, "gui.neroeconomy.hub.invest.cash_in", armed("redeem|" + row.id()));
            } else {
                boolean shown = sellQuoteShown(row);
                this.sellButton.active = !shown || header(InvestPages.Q_OK) == 1L;
                String key = !shown ? "gui.neroeconomy.hub.invest.sell"
                        : reduced() ? "gui.neroeconomy.hub.invest.accept_less" : "gui.neroeconomy.hub.invest.sell_confirm";
                long accepted = reduced() ? header(InvestPages.Q_PAYABLE) : -1L;
                label(this.sellButton, key, armed("sell|" + row.id() + "|" + accepted));
            }
        }
    }

    // --- drawing -----------------------------------------------------------------------------

    private static Component price(long cents) { return Component.literal(PriceText.credits(cents)); }

    private static Component signed(long value) {
        return Component.literal(value > 0L ? "+" + value : Long.toString(value));
    }

    /** The short plain label of a risk ("Steady", "Risky", ...). */
    private static Component risk(String riskKey) {
        return riskKey == null || riskKey.isEmpty() ? Component.empty() : Component.translatable(riskKey + ".short");
    }

    @Override
    void draw(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        if (players()) {
            if (company()) drawCompany(g);
            else drawCompanies(g);
            return;
        }
        if (practice()) {
            s.fill(g, 8, 35, 240, 12, BANNER);
            s.text(g, Component.translatable(this.page.key(InvestPages.BANNER),
                    header(InvestPages.PLAY_BALANCE)), 11, 37, 186, TexturedContainerScreen.TITLE);
        } else if (header(InvestPages.EXCHANGE_ON) != 1L) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.closed"), 8, 37, 240, EconomyHubScreen.WARNING);
        } else {
            s.text(g, Component.translatable(portfolio() ? "gui.neroeconomy.hub.invest.portfolio_hint"
                    : this.step == Step.PICK ? "gui.neroeconomy.hub.invest.step1" : "gui.neroeconomy.hub.invest.step2"),
                    8, 37, 240, TexturedContainerScreen.SUBTLE);
        }
        if (portfolio()) drawPortfolio(g);
        else if (this.step == Step.PICK) drawPick(g);
        else drawAmount(g);
        if (armed("reset")) s.text(g, Component.translatable("gui.neroeconomy.hub.invest.reset_confirm"), 8, 212, 240,
                EconomyHubScreen.WARNING);
    }

    private void drawPick(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        drawRows(g, "gui.neroeconomy.hub.invest.none", (row, top) -> {
            int y = top + 2;
            boolean picked = row.id().equals(this.selected);
            boolean bond = row.flag(InvestPages.FLAG_BOND);
            s.text(g, Component.translatable(row.title()), 10, y, 104, picked ? TexturedContainerScreen.SELECTED
                    : TexturedContainerScreen.TITLE);
            s.text(g, risk(row.arg(0)), 116, y, 64, row.flag(InvestPages.FLAG_STOPPED) ? EconomyHubScreen.BAD
                    : TexturedContainerScreen.SUBTLE);
            Component right;
            if (bond) right = Component.translatable("gui.neroeconomy.hub.invest.bond_rate",
                    PriceText.percent((int) row.num(0)), row.num(1));
            else if (row.flag(InvestPages.FLAG_STOPPED)) right = Component.translatable("gui.neroeconomy.hub.invest.paused");
            else if (this.advanced) right = Component.translatable("gui.neroeconomy.hub.invest.ask_bid", price(row.num(0)),
                    price(row.num(1)));
            else right = Component.translatable("gui.neroeconomy.hub.invest.each", price(row.num(0)));
            s.textRight(g, right, 246, y, bond ? EconomyHubScreen.GOOD : TexturedContainerScreen.CREDIT);
        });
        drawPageText(g, 54, 153);
        if (header(InvestPages.PICKED) == 1L) {
            if (header(InvestPages.PICK_BOND) == 1L) {
                s.wrapped(g, Component.translatable(this.page.key(InvestPages.PICK_NAME) + ".description"), 8, 170, 240,
                        TexturedContainerScreen.SUBTLE);
            } else {
                drawChart(g, 8, 168, 240, 38);
            }
        } else {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.pick_hint"), 8, 170, 240,
                    TexturedContainerScreen.SUBTLE);
        }
    }

    private void drawAmount(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        String name = this.page.key(InvestPages.PICK_NAME);
        s.text(g, name.isEmpty() ? Component.empty() : Component.translatable(name), 8, 50, 240,
                TexturedContainerScreen.TITLE);
        String riskKey = this.page.key(InvestPages.PICK_RISK);
        s.text(g, riskKey.isEmpty() ? Component.empty() : Component.translatable(riskKey), 8, 59, 240,
                TexturedContainerScreen.SUBTLE);
        String status = this.page.key(InvestPages.PICK_STATUS);
        if (!status.isEmpty()) s.text(g, Component.translatable(status, 0L, 0L), 8, 68, 240, EconomyHubScreen.BAD);
        if (header(InvestPages.PICK_BOND) != 1L) drawChart(g, 8, 78, 240, 34);
        else s.wrapped(g, Component.translatable(name + ".description"), 8, 80, 240, TexturedContainerScreen.SUBTLE);
        boolean bond = header(InvestPages.PICK_BOND) == 1L;
        if (!quoteShown()) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.amount_hint"), 8, 138, 240,
                    TexturedContainerScreen.SUBTLE);
            return;
        }
        if (!quoteOk()) {
            String reason = this.page.key(InvestPages.Q_REASON);
            s.wrapped(g, reason.isEmpty() ? Component.translatable("gui.neroeconomy.hub.invest.cannot")
                    : Component.translatable(reason, 0L, 0L), 8, 138, 240, EconomyHubScreen.BAD);
            return;
        }
        if (bond) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.quote_bond", header(InvestPages.Q_TOTAL),
                    header(InvestPages.Q_GAIN), header(InvestPages.Q_UNITS)), 8, 138, 240, TexturedContainerScreen.CREDIT);
        } else {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.quote_buy", header(InvestPages.Q_NET),
                    header(InvestPages.Q_FEE)), 8, 138, 240, TexturedContainerScreen.CREDIT);
            s.text(g, this.advanced
                    ? Component.translatable("gui.neroeconomy.hub.invest.quote_units", header(InvestPages.Q_UNITS),
                            price(header(InvestPages.Q_UNIT)), header(InvestPages.Q_TOTAL), header(InvestPages.Q_FEE))
                    : Component.translatable("gui.neroeconomy.hub.invest.quote_units_plain", header(InvestPages.Q_UNITS)),
                    8, 148, 240, TexturedContainerScreen.SUBTLE);
        }
        if (header(InvestPages.O_SHOWN) == 1L) drawWeek(g, 8, 160);
        if (armed("buy|" + this.quotedCredits)) {
            Component line = bond
                    ? Component.translatable("gui.neroeconomy.hub.invest.confirm_bond", header(InvestPages.Q_TOTAL),
                            Component.translatable(name), header(InvestPages.Q_GAIN))
                    : Component.translatable("gui.neroeconomy.hub.invest.confirm_buy", header(InvestPages.Q_NET),
                            header(InvestPages.Q_UNITS), Component.translatable(name));
            s.text(g, line, 8, 190, 240, EconomyHubScreen.WARNING);
        }
    }

    /** The "what could happen in a week" strip: bad, typical and good, in credits back. */
    private void drawWeek(GuiGraphicsExtractor g, int x, int y) {
        EconomyHubScreen s = this.screen;
        s.text(g, Component.translatable("gui.neroeconomy.hub.invest.week", header(InvestPages.O_DAYS)), x, y, 240,
                TexturedContainerScreen.SUBTLE);
        String[] labels = { "gui.neroeconomy.hub.invest.week.bad", "gui.neroeconomy.hub.invest.week.typical",
                "gui.neroeconomy.hub.invest.week.good" };
        long[] values = { header(InvestPages.O_BAD), header(InvestPages.O_TYPICAL), header(InvestPages.O_GOOD) };
        int[] colours = { EconomyHubScreen.BAD, TexturedContainerScreen.TITLE, EconomyHubScreen.GOOD };
        for (int index = 0; index < 3; index++) {
            int left = x + index * 80;
            s.fill(g, left, y + 10, 78, 18, CHART_BACK);
            s.text(g, Component.translatable(labels[index]), left + 3, y + 11, 72, TexturedContainerScreen.SUBTLE);
            s.text(g, credits(values[index]), left + 3, y + 20, 72, colours[index]);
        }
    }

    /**
     * The price line: the recent prices on the left, the daily history on the right, each drawn as
     * one-pixel fills scaled to its own range. A split is marked with a yellow line on the day it
     * happened; a halted share with a red end mark.
     */
    private void drawChart(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        EconomyHubScreen s = this.screen;
        long[] series = this.page.series();
        int recent = (int) Math.max(0L, Math.min(series.length, header(InvestPages.CHART_RECENT_COUNT)));
        if (series.length == 0) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.no_chart"), x, y + 2, w,
                    TexturedContainerScreen.SUBTLE);
            return;
        }
        int recentW = w * 3 / 5 - 2;
        int dailyW = w - recentW - 4;
        long[] first = java.util.Arrays.copyOfRange(series, 0, recent);
        long[] second = java.util.Arrays.copyOfRange(series, recent, series.length);
        line(g, first, x, y, recentW, h, -1);
        line(g, second, x + recentW + 4, y, dailyW, h, (int) header(InvestPages.CHART_SPLIT));
        s.text(g, Component.translatable("gui.neroeconomy.hub.invest.chart_recent"), x + 2, y + 1, recentW,
                TexturedContainerScreen.SUBTLE);
        s.text(g, Component.translatable("gui.neroeconomy.hub.invest.chart_daily"), x + recentW + 6, y + 1, dailyW,
                TexturedContainerScreen.SUBTLE);
        if (header(InvestPages.CHART_HALTED) == 1L) {
            s.fill(g, x + recentW - 3, y, 3, h, EconomyHubScreen.BAD);
            s.textRight(g, Component.translatable("gui.neroeconomy.hub.invest.paused"), x + recentW - 5, y + h - 9,
                    EconomyHubScreen.BAD);
        }
    }

    private void line(GuiGraphicsExtractor g, long[] points, int x, int y, int w, int h, int marker) {
        EconomyHubScreen s = this.screen;
        s.fill(g, x, y, w, h, CHART_BACK);
        if (points.length == 0 || w < 2) return;
        long low = Long.MAX_VALUE;
        long high = Long.MIN_VALUE;
        for (long point : points) {
            low = Math.min(low, point);
            high = Math.max(high, point);
        }
        long range = Math.max(1L, high - low);
        int top = y + 10;
        int height = Math.max(2, h - 12);
        int previous = -1;
        for (int column = 0; column < w; column++) {
            int index = points.length == 1 ? 0 : (int) ((long) column * (points.length - 1) / Math.max(1, w - 1));
            int py = top + height - 1 - (int) ((points[index] - low) * (height - 1) / range);
            int from = previous < 0 ? py : Math.min(previous, py);
            int to = previous < 0 ? py : Math.max(previous, py);
            s.fill(g, x + column, from, 1, to - from + 1, CHART_LINE);
            previous = py;
        }
        if (marker >= 0 && marker < points.length && points.length > 1) {
            int mx = x + (int) ((long) marker * (w - 1) / (points.length - 1));
            s.fill(g, mx, y + 9, 1, h - 9, EconomyHubScreen.WARNING);
        }
    }

    private void drawPortfolio(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        long difference = header(InvestPages.P_DIFFERENCE);
        s.text(g, Component.translatable("gui.neroeconomy.hub.invest.totals", header(InvestPages.P_COST),
                header(InvestPages.P_VALUE), signed(difference)), 8, 50, 240,
                difference < 0L ? EconomyHubScreen.BAD : difference > 0L ? EconomyHubScreen.GOOD : TexturedContainerScreen.TITLE);
        s.text(g, Component.translatable("gui.neroeconomy.hub.invest.limits", header(InvestPages.P_BONDS),
                header(InvestPages.P_INVESTED), header(InvestPages.P_LIMIT)), 8, 60, 240, TexturedContainerScreen.SUBTLE);
        Component dividend = header(InvestPages.P_LAST_DIVIDEND) <= 0L
                ? Component.translatable("gui.neroeconomy.hub.invest.dividend_none")
                : header(InvestPages.P_DIVIDEND_SCALED) == 1L
                        ? Component.translatable("gui.neroeconomy.hub.invest.dividend_scaled",
                                header(InvestPages.P_LAST_DIVIDEND), header(InvestPages.P_DIVIDEND_PERCENT))
                        : Component.translatable("gui.neroeconomy.hub.invest.dividend", header(InvestPages.P_LAST_DIVIDEND));
        s.text(g, dividend, 8, 70, 240, TexturedContainerScreen.SUBTLE);
        drawRows(g, "gui.neroeconomy.hub.invest.portfolio_empty", (row, top) -> {
            boolean picked = row.id().equals(this.selected);
            int colour = picked ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE;
            if (row.flag(InvestPages.FLAG_BOND)) {
                s.text(g, Component.translatable(row.title()), 10, top + 1, 120, colour);
                s.textRight(g, Component.translatable("gui.neroeconomy.hub.invest.bond_held", row.num(0), row.num(1)), 246,
                        top + 1, EconomyHubScreen.GOOD);
                s.text(g, row.flag(InvestPages.FLAG_MATURED) ? Component.translatable("gui.neroeconomy.hub.invest.matured")
                        : Component.translatable("gui.neroeconomy.hub.invest.matures", timeLeft(row.num(2))), 10, top + 8, 236,
                        TexturedContainerScreen.SUBTLE);
                return;
            }
            s.text(g, Component.translatable(row.title()), 10, top + 1, 110, colour);
            long diff = row.num(3);
            s.textRight(g, Component.translatable("gui.neroeconomy.hub.invest.worth", row.num(2), signed(diff)), 246,
                    top + 1, diff < 0L ? EconomyHubScreen.BAD : diff > 0L ? EconomyHubScreen.GOOD : TexturedContainerScreen.TITLE);
            Component second;
            if (!row.arg(0).isEmpty()) second = Component.translatable(row.arg(0), 0L, 0L);
            else if (this.advanced) second = row.num(5) > 0L
                    ? Component.translatable("gui.neroeconomy.hub.invest.units_wait", row.num(0), row.num(4), timeLeft(row.num(5)))
                    : Component.translatable("gui.neroeconomy.hub.invest.units", row.num(0), row.num(4));
            else second = Component.translatable("gui.neroeconomy.hub.invest.put_in", row.num(1));
            s.text(g, second, 10, top + 8, 236, row.arg(0).isEmpty() ? TexturedContainerScreen.SUBTLE : EconomyHubScreen.BAD);
        });
        drawPageText(g, 54, 185);
        HubPage.Row row = selectedRow();
        if (row == null) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.portfolio_pick"), 8, 200, 240,
                    TexturedContainerScreen.SUBTLE);
            return;
        }
        if (row.flag(InvestPages.FLAG_BOND)) {
            Component line = row.flag(InvestPages.FLAG_MATURED)
                    ? Component.translatable("gui.neroeconomy.hub.invest.cash_in_matured", row.num(0) + row.num(1))
                    : Component.translatable("gui.neroeconomy.hub.invest.cash_in_early", row.num(0), row.num(1));
            s.wrapped(g, line, 8, 200, 240, armed("redeem|" + row.id()) ? EconomyHubScreen.WARNING
                    : TexturedContainerScreen.SUBTLE);
            return;
        }
        if (!sellQuoteShown(row)) {
            s.text(g, Component.translatable("gui.neroeconomy.hub.invest.sell_hint"), 8, 200, 240,
                    TexturedContainerScreen.SUBTLE);
            return;
        }
        if (header(InvestPages.Q_OK) != 1L) {
            String reason = this.page.key(InvestPages.Q_REASON);
            Component why = reason.isEmpty() ? Component.translatable("gui.neroeconomy.hub.invest.cannot")
                    : Component.translatable(reason, header(InvestPages.Q_PAYABLE), header(InvestPages.Q_GAIN));
            s.wrapped(g, why, 8, 200, 240, EconomyHubScreen.BAD);
            return;
        }
        long accepted = reduced() ? header(InvestPages.Q_PAYABLE) : -1L;
        int colour = armed("sell|" + row.id() + "|" + accepted) ? EconomyHubScreen.WARNING : TexturedContainerScreen.TITLE;
        if (reduced()) {
            s.wrapped(g, Component.translatable("gui.neroeconomy.hub.invest.reduced", header(InvestPages.Q_PAYABLE),
                    header(InvestPages.Q_GAIN), header(InvestPages.Q_FORFEIT), header(InvestPages.Q_NET)), 8, 200, 240,
                    colour);
        } else if (header(InvestPages.Q_LOSS) > 0L) {
            s.wrapped(g, Component.translatable("gui.neroeconomy.hub.invest.sell_loss", header(InvestPages.Q_UNITS),
                    header(InvestPages.Q_NET), header(InvestPages.Q_LOSS), header(InvestPages.Q_FEE)), 8, 200, 240, colour);
        } else {
            s.wrapped(g, Component.translatable("gui.neroeconomy.hub.invest.sell_gain", header(InvestPages.Q_UNITS),
                    header(InvestPages.Q_NET), header(InvestPages.Q_GAIN), header(InvestPages.Q_FEE)), 8, 200, 240, colour);
        }
    }

    /**
     * The price chart's hover: which half is under the pointer, the latest price, the low and high in
     * view and the change across it, at the same rectangles {@link #drawPick} and {@link #drawAmount}
     * draw it. Null when the pointer is not over a drawn chart.
     */
    private Component chartTooltip(int x, int y) {
        if (portfolio() || players() || header(InvestPages.PICK_BOND) == 1L) return null;
        int cx = 8;
        int cy;
        int h;
        if (this.step == Step.PICK) {
            if (header(InvestPages.PICKED) != 1L) return null;
            cy = 168;
            h = 38;
        } else {
            cy = 78;
            h = 34;
        }
        int w = 240;
        if (x < cx || x >= cx + w || y < cy || y >= cy + h) return null;
        long[] series = this.page.series();
        if (series.length == 0) return null;
        int recent = (int) Math.max(0L, Math.min(series.length, header(InvestPages.CHART_RECENT_COUNT)));
        int recentW = w * 3 / 5 - 2;
        java.util.List<Component> lines = new java.util.ArrayList<>();
        if (x < cx + recentW) {
            GaugeTooltips.priceSeries(lines, false, java.util.Arrays.copyOfRange(series, 0, recent),
                    header(InvestPages.CHART_HALTED) == 1L, false);
        } else if (x >= cx + recentW + 4) {
            GaugeTooltips.priceSeries(lines, true, java.util.Arrays.copyOfRange(series, recent, series.length),
                    false, header(InvestPages.CHART_SPLIT) >= 0L);
        } else {
            return null;
        }
        return GaugeTooltips.joined(lines);
    }

    @Override
    Component tooltipAt(int x, int y) {
        if (practice() && y >= 35 && y < 47 && x < 198) return Component.translatable("gui.neroeconomy.hub.invest.practice_banner.tooltip");
        HubPage.Row row = rowAt(x, y);
        if (company()) return row == null ? companyTooltip(x, y) : orderTooltip(row);
        if (companies()) return row == null ? null : Component.translatable(row.flag(InvestPages.FLAG_VOTE)
                ? I + "players_row_vote.tooltip" : I + "players_row.tooltip", named(row.arg(0)));
        if (row == null) {
            Component chart = chartTooltip(x, y);
            if (chart != null) return chart;
            if (!portfolio() && this.step == Step.AMOUNT && y >= 160 && y < 190)
                return Component.translatable("gui.neroeconomy.hub.invest.week.tooltip");
            if (portfolio() && y >= 50 && y < 80) return Component.translatable("gui.neroeconomy.hub.invest.totals.tooltip");
            return null;
        }
        if (portfolio()) return row.flag(InvestPages.FLAG_BOND)
                ? Component.translatable("gui.neroeconomy.hub.invest.bond_held.tooltip")
                : Component.translatable("gui.neroeconomy.hub.invest.holding.tooltip", row.num(0), row.num(1), row.num(2),
                        row.num(4));
        if (row.flag(InvestPages.FLAG_BOND)) return Component.translatable(row.title() + ".description");
        Component risk = row.arg(0).isEmpty() ? Component.empty() : Component.translatable(row.arg(0));
        return this.advanced ? Component.translatable("gui.neroeconomy.hub.invest.product.tooltip_advanced", risk,
                price(row.num(0)), price(row.num(1)), price(row.num(2)), PriceText.percent((int) row.num(3)),
                PriceText.percent((int) row.num(4)))
                : Component.translatable("gui.neroeconomy.hub.invest.product.tooltip", risk);
    }
}
