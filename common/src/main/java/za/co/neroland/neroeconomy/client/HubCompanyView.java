package za.co.neroland.neroeconomy.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyNames;
import za.co.neroland.neroeconomy.hub.CompanyPages;
import za.co.neroland.neroeconomy.hub.HubAction;
import za.co.neroland.neroeconomy.hub.HubAction.CompanyView;
import za.co.neroland.neroeconomy.hub.HubPage;
import za.co.neroland.neroeconomy.hub.SharePages;

/**
 * The Company tab: the player's companies and invitations, and for the one on screen its overview,
 * staff, invitations, books, shares and settings, each showing only what the player's role allows; at a
 * Company Registry also the founding form. The server checks the role again on every press. Pay-in,
 * profit share, removing, handing over, leaving, founding, closing, going on the stock market and
 * every order for shares take a second press.
 */
final class HubCompanyView extends HubSharesTab {
    private static final String K = "gui.neroeconomy.hub.company.";
    private static final int WORKER = 1;
    private static final int MANAGER = 2;
    private static final int OWNER = 3;

    private EditBox first;
    private EditBox second;
    private EditBox third;
    private EditBox fourth;
    private Button primary;
    private Button secondary;
    private Button removeButton;
    private Button strong;
    private Button vote;
    private CompanyLogo logo = CompanyLogo.DEFAULT;
    /** Whether the player has changed the logo shown in a form; until then it follows the page. */
    private boolean logoTouched;
    private boolean asManager;
    private boolean asFounder;

    HubCompanyView(EconomyHubScreen screen, HubIntents intents, HubPage page) {
        super(screen, intents, page);
        layout();
    }

    private CompanyView view() { return CompanyView.byOrdinal(header(CompanyPages.VIEW)); }

    private int role() { return (int) header(CompanyPages.ROLE); }

    private boolean company() { return !this.page.key(CompanyPages.NAME).isEmpty(); }

    private boolean enabled() { return header(CompanyPages.ENABLED) == 1L; }

    /** Whether nothing can be done here: companies are off, and there is no share order to cancel either. */
    private boolean shut() { return !enabled() && view() != CompanyView.SHARES; }

    /** Somebody who only holds shares of a company on the stock market: they see what everybody sees. */
    private boolean investor() { return listed() && role() == 0; }

    private void layout() {
        this.listX = 8;
        this.listW = 240;
        this.visibleRows = 0;
        switch (view()) {
            case HOME -> list(82, 16, CompanyPages.HOME_ROWS);
            case STAFF -> list(38, 20, CompanyPages.STAFF_ROWS);
            case INVITE -> list(38, 16, CompanyPages.INVITE_ROWS);
            case BOOKS -> list(108, 11, CompanyPages.BOOK_ROWS);
            case SHARES -> list(168, 11, listed() ? CompanyPages.ORDER_ROWS : 0);
            default -> { }
        }
    }

    private void list(int y, int height, int rows) {
        this.listY = y;
        this.rowH = height;
        this.visibleRows = shut() ? 0 : rows;
    }

    /** What decides which controls there are: when it changes they are built again. */
    private String shape() {
        return view() + "|" + role() + "|" + company() + "|" + enabled() + "|" + header(CompanyPages.AT_REGISTRY) + "|"
                + header(CompanyPages.ACTING) + "|" + (header(CompanyPages.VOTE_LEFT) > 0L) + "|"
                + header(SharePages.VOTE) + "|" + header(SharePages.VOTE_MINE) + "|" + header(SharePages.LISTED) + "|"
                + header(SharePages.PAUSED) + "|" + barMet() + "|"
                + header(CompanyPages.FOUNDING) + "|" + header(CompanyPages.OWNER_AWAY) + "|"
                + (header(CompanyPages.COMPANIES) > 0L);
    }

    @Override
    void accept(HubPage next) {
        String was = shape();
        CompanyView before = view();
        String name = this.page.key(CompanyPages.NAME);
        super.accept(next);
        if (before != view() || !name.equals(this.page.key(CompanyPages.NAME)) && before != CompanyView.MANAGE) {
            this.selected = null;
            this.first = this.second = this.third = this.fourth = null;
            this.logoTouched = false;
            disarm();
        }
        if (!this.logoTouched && view() == CompanyView.MANAGE)
            this.logo = CompanyLogo.unpack((int) header(CompanyPages.LOGO));
        if (!was.equals(shape())) {
            layout();
            this.screen.rebuild();
        }
    }

    // --- sending -----------------------------------------------------------------------------

    private void send(HubAction action, long a, long b, String text) { this.intents.send(action, null, a, b, text); }

    private void sendRow(HubAction action, long a, long b) {
        HubPage.Row row = selectedRow();
        if (row != null) this.intents.send(action, row.id(), a, b, "");
    }

    /** A whole number of 0 or more from a box, or -1 when it holds anything else. */
    private static long amount(EditBox box) {
        return "0".equals(value(box)) ? 0L : number(box);
    }

    // --- the controls ------------------------------------------------------------------------

    private void tab(CompanyView target, String name, int left, int w) {
        this.screen.button(Component.translatable(K + "tab." + name), K + "tab." + name + ".tooltip", left, 20, w, 14,
                () -> send(HubAction.COMPANY_VIEW, target.ordinal(), 0L, "")).active = view() != target;
    }

    private Button add(String name, int x, int y, int w, Runnable action) {
        return this.screen.button(Component.translatable(K + name), K + name + ".tooltip", x, y, w, 14, action);
    }

    private EditBox field(EditBox old, String name, int x, int y, int w, int most) {
        return this.screen.box(old, K + name, x, y, w, most);
    }

    @Override
    void init() {
        layout();
        this.primary = this.secondary = this.removeButton = this.strong = this.vote = null;
        if (shut()) return;
        if (!enabled()) {
            initShares();
            return;
        }
        if (view() == CompanyView.FOUND) tab(CompanyView.HOME, "back", 8, 40);
        else if (company() || header(CompanyPages.COMPANIES) > 0L) {
            tab(CompanyView.HOME, "home", 8, 30);
            tab(CompanyView.OVERVIEW, "overview", 39, 25);
            if (role() >= WORKER) tab(CompanyView.STAFF, "staff", 65, 31);
            if (!investor()) tab(CompanyView.BOOKS, "books", 97, 33);
            if (role() >= WORKER) tab(CompanyView.SHARES, "shares", 131, 39);
            if (role() >= MANAGER) tab(CompanyView.INVITE, "invite", 171, 33);
            if (role() >= OWNER) tab(CompanyView.MANAGE, "manage", 205, 43);
        }
        switch (view()) {
            case HOME -> initHome();
            case OVERVIEW -> initOverview();
            case STAFF -> initStaff();
            case INVITE -> initInvite();
            case BOOKS -> pageButtons(8, 180);
            case SHARES -> initShares();
            case MANAGE -> initManage();
            case FOUND -> initFound();
            default -> { }
        }
    }

    private void initHome() {
        pageButtons(8, 182);
        this.first = field(this.first, "capital", 108, 182, 62, 13);
        this.primary = this.screen.button(Component.empty(), K + "open.tooltip", 174, 182, 74, 14, this::openOrAccept);
        this.secondary = add("decline", 174, 200, 74, () -> sendRow(HubAction.COMPANY_DECLINE, 0L, 0L));
        if (header(CompanyPages.AT_REGISTRY) == 1L)
            add("found", 8, 200, 110, () -> send(HubAction.COMPANY_VIEW, CompanyView.FOUND.ordinal(), 0L, ""));
    }

    private static boolean invite(HubPage.Row row) { return row != null && CompanyPages.ROW_INVITE.equals(row.title()); }

    private static boolean founderInvite(HubPage.Row row) { return invite(row) && row.flag(CompanyPages.FLAG_FOUNDER); }

    private void openOrAccept() {
        HubPage.Row row = selectedRow();
        if (row == null) return;
        if (!invite(row)) {
            sendRow(HubAction.COMPANY_PICK, 0L, 0L);
            return;
        }
        long capital = founderInvite(row) ? number(this.first) : 0L;
        if (capital < 0L) return;
        press("accept|" + row.id() + "|" + capital, () -> sendRow(HubAction.COMPANY_ACCEPT, capital, 0L));
    }

    private void initOverview() {
        if (role() > 0) {
            boolean acting = header(CompanyPages.ACTING) == 1L;
            add(acting ? "act_self" : "act", 8, 128, 126, () -> send(HubAction.COMPANY_ACT, acting ? 0L : 1L, 0L, ""));
            this.first = field(this.first, "pay_in_amount", 8, 146, 72, 13);
            this.primary = add("pay_in", 84, 146, 50, () -> {
                long credits = number(this.first);
                if (credits > 0L) press("pay|" + credits, () -> send(HubAction.COMPANY_PAY_IN, credits, 0L, ""));
            });
            if (role() < OWNER)
                this.secondary = add("leave", 184, 146, 64, () -> press("leave", () ->
                        send(HubAction.COMPANY_LEAVE, 0L, 0L, "")));
        }
        if (header(CompanyPages.VOTE_LEFT) > 0L && header(CompanyPages.MY_SHARES) > 0L) {
            voteButtons(HubAction.COMPANY_VOTE, 110);
        }
    }

    // --- the stock market --------------------------------------------------------------------

    /** Whether the company has everything it needs to go on the market. */
    private boolean barMet() {
        return header(SharePages.DAYS) >= header(SharePages.DAYS_NEEDED)
                && header(SharePages.SALES) >= header(SharePages.SALES_NEEDED)
                && header(SharePages.CUSTOMERS) >= header(SharePages.CUSTOMERS_NEEDED);
    }

    private boolean owns() { return enabled() && role() >= OWNER && header(SharePages.PAUSED) != 1L; }

    private void initShares() {
        if (voting() && header(SharePages.HELD) > 0L) voteButtons(HubAction.COMPANY_VOTE, 84);
        if (listed()) {
            pageButtons(8, 204);
            if (role() >= OWNER) this.strong = add("order_cancel", 150, 204, 98,
                    () -> sendRow(HubAction.COMPANY_ORDER_CANCEL, 0L, 0L));
            if (!owns()) return;
            this.first = field(this.first, "share_count", 8, 108, 58, 7);
            this.second = field(this.second, "share_price", 70, 108, 58, 10);
            this.primary = add("issue", 132, 108, 58, () -> shares("issue", HubAction.COMPANY_ISSUE_VOTE));
            this.secondary = add("buy_back", 194, 108, 54, () -> shares("back", HubAction.COMPANY_BUY_BACK));
        } else if (owns() && barMet()) {
            this.first = field(this.first, "share_count", 8, 124, 70, 7);
            this.second = field(this.second, "share_price", 82, 124, 70, 10);
            this.primary = add("go_public", 156, 124, 92, () -> shares("list", HubAction.COMPANY_LIST));
        }
    }

    private String sharesKey(String what) { return what + "|" + number(this.first) + "|" + number(this.second); }

    private void shares(String what, HubAction action) {
        long count = number(this.first);
        long price = number(this.second);
        if (total(this.first, this.second) > 0L) press(sharesKey(what), () -> {
            send(action, count, price, "");
            this.first.setValue("");
            this.second.setValue("");
        });
    }

    private void tickShares() {
        if (this.strong != null) this.strong.active = order(selectedRow());
        if (this.primary == null) return;
        if (!this.armedFor.isEmpty() && !armed(sharesKey("issue")) && !armed(sharesKey("back"))
                && !armed(sharesKey("list"))) disarm();
        boolean typed = total(this.first, this.second) > 0L;
        if (!listed()) {
            this.primary.active = typed && number(this.first) <= header(SharePages.TOTAL);
            label(this.primary, K + "go_public", armed(sharesKey("list")));
            return;
        }
        // One vote at a time, and no buying back above a share's worth or while new shares are for sale.
        this.primary.active = typed && !voting();
        label(this.primary, K + "issue", armed(sharesKey("issue")));
        this.secondary.active = typed && header(SharePages.NEW) == 0L
                && number(this.second) <= header(SharePages.BACK_MOST);
        label(this.secondary, K + "buy_back", armed(sharesKey("back")));
    }

    /** One thing a company still needs: its name, how far it is, and a bar. */
    private void progress(GuiGraphicsExtractor g, String name, long have, long need, int y) {
        EconomyHubScreen s = this.screen;
        boolean met = have >= need;
        Component value = Component.translatable(K + name + ".value", Math.min(have, need), need);
        readout(g, K + name, value, 8, y, 240, met ? EconomyHubScreen.GOOD : TexturedContainerScreen.TITLE);
        s.fill(g, 8, y + 10, 240, 3, 0x60000000);
        int filled = met ? 240 : (int) (240.0D * Math.max(0L, have) / Math.max(1L, need));
        s.fill(g, 8, y + 10, filled, 3, met ? EconomyHubScreen.GOOD : EconomyHubScreen.WARNING);
    }

    private Component candidate() { return named(this.page.key(CompanyPages.CANDIDATE)); }

    private void drawShares(GuiGraphicsExtractor g) {
        if (listed()) drawListed(g);
        else drawUnlisted(g);
    }

    private void drawUnlisted(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        s.wrapped(g, Component.translatable(K + "market_about"), 8, 38, 240, TexturedContainerScreen.SUBTLE);
        progress(g, "bar_days", header(SharePages.DAYS), header(SharePages.DAYS_NEEDED), 68);
        progress(g, "bar_sales", header(SharePages.SALES), header(SharePages.SALES_NEEDED), 84);
        progress(g, "bar_customers", header(SharePages.CUSTOMERS), header(SharePages.CUSTOMERS_NEEDED), 100);
        if (this.primary == null) {
            s.wrapped(g, Component.translatable(K + (header(SharePages.PAUSED) == 1L ? "market_closed"
                    : !barMet() ? "bar_hint" : "bar_owner")), 8, 124, 240, header(SharePages.PAUSED) == 1L
                            ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
            return;
        }
        long all = header(SharePages.TOTAL);
        long added = number(this.first);
        if (added > all) {
            s.wrapped(g, Component.translatable(K + "list_too_many", all), 8, 144, 240, EconomyHubScreen.WARNING);
            return;
        }
        if (total(this.first, this.second) <= 0L) {
            s.wrapped(g, Component.translatable(K + "list_hint", all), 8, 144, 240, TexturedContainerScreen.SUBTLE);
            return;
        }
        drawDilution(g, 144);
        s.text(g, Component.translatable(K + "list_money", total(this.first, this.second)), 8, 164, 240,
                TexturedContainerScreen.CREDIT);
        boolean sure = armed(sharesKey("list"));
        s.wrapped(g, Component.translatable(K + (sure ? "confirm_list" : "list_forever")), 8, 176, 240,
                sure ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
    }

    /** "You hold 33 %. After this you hold 22 %." and that the same goes for every other owner. */
    private void drawDilution(GuiGraphicsExtractor g, int y) {
        long all = header(SharePages.TOTAL);
        long mine = header(SharePages.HELD);
        this.screen.text(g, Component.translatable(K + "dilution", SharePages.percent(mine, all),
                SharePages.percent(mine, all + number(this.first))), 8, y, 240, TexturedContainerScreen.TITLE);
        this.screen.text(g, Component.translatable(K + "dilution_all"), 8, y + 10, 240, TexturedContainerScreen.SUBTLE);
    }

    private void drawListed(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        int title = TexturedContainerScreen.TITLE;
        long all = header(SharePages.TOTAL);
        readout(g, S + "last", credits(header(SharePages.LAST)), 8, 38, 116, TexturedContainerScreen.CREDIT);
        readout(g, S + "worth", credits(header(SharePages.WORTH)), 134, 38, 114, TexturedContainerScreen.CREDIT);
        readout(g, S + "total", Component.literal(String.valueOf(all)), 8, 49, 116, title);
        readout(g, S + "today", Component.translatable(S + "range", header(SharePages.LOW), header(SharePages.HIGH)),
                134, 49, 114, title);
        readout(g, S + "for_sale", Component.literal(String.valueOf(header(SharePages.FOR_SALE))), 8, 60, 116, title);
        readout(g, S + "wanted", Component.literal(String.valueOf(header(SharePages.WANTED))), 134, 60, 114, title);
        readout(g, S + "mine", Component.translatable(S + "percent", SharePages.percent(header(SharePages.HELD), all)), 8,
                71, 116, title);
        readout(g, S + "new", Component.literal(String.valueOf(header(SharePages.NEW))), 134, 71, 114, title);
        if (voting()) drawVote(g, candidate(), 8, 84, 172);
        else s.wrapped(g, Component.translatable(K + "own_shares_hint"), 8, 84, 240, TexturedContainerScreen.SUBTLE);
        if (this.primary != null) {
            long count = number(this.first);
            long total = total(this.first, this.second);
            if (armed(sharesKey("issue"))) {
                long mine = header(SharePages.HELD);
                s.wrapped(g, Component.translatable(K + "confirm_issue", count, number(this.second),
                        SharePages.percent(mine, all), SharePages.percent(mine, all + count)), 8, 125, 240,
                        EconomyHubScreen.WARNING);
            } else if (armed(sharesKey("back"))) s.wrapped(g, Component.translatable(K + "confirm_back", count,
                    number(this.second), total), 8, 125, 240, EconomyHubScreen.WARNING);
            else s.wrapped(g, header(SharePages.BACK_MOST) > 0L
                    ? Component.translatable(K + "issue_hint", header(SharePages.BACK_MOST), header(CompanyPages.FREE))
                    : Component.translatable(K + "no_back_hint", header(SharePages.LOW), header(SharePages.WORTH)), 8, 125,
                        240, TexturedContainerScreen.SUBTLE);
        } else if (!enabled()) s.wrapped(g, Component.translatable(K + "paused_orders"), 8, 108, 240,
                EconomyHubScreen.WARNING);
        else s.wrapped(g, Component.translatable(K + (header(SharePages.PAUSED) == 1L ? "market_closed"
                : "market_owner")), 8, 108, 240, header(SharePages.PAUSED) == 1L ? EconomyHubScreen.WARNING
                        : TexturedContainerScreen.SUBTLE);
        s.text(g, Component.translatable(K + "orders"), 8, 157, 240, title);
        drawRows(g, K + "no_orders", (row, top) -> drawOrder(g, row, top, this.listW));
        drawPageText(g, 54, 207);
    }

    private Component sharesTooltip(int x, int y) {
        Component vote = voteTooltip(candidate(), x, y);
        if (vote != null) return vote;
        if (listed()) {
            if (y < 38 || y >= 82) return null;
            int line = (y - 38) / 11;
            return Component.translatable(S + (x < 128 ? switch (line) {
                case 0 -> "last";
                case 1 -> "total";
                case 2 -> "for_sale";
                default -> "mine";
            } : switch (line) {
                case 0 -> "worth";
                case 1 -> "today";
                case 2 -> "wanted";
                default -> "new";
            }) + ".tooltip");
        }
        if (y < 68 || y >= 116) return null;
        return Component.translatable(K + (y < 84 ? "bar_days" : y < 100 ? "bar_sales" : "bar_customers") + ".tooltip");
    }

    private void initStaff() {
        pageButtons(8, 162);
        if (role() >= OWNER) {
            this.primary = this.screen.button(Component.empty(), K + "role.tooltip", 150, 162, 98, 14, () -> {
                HubPage.Row row = selectedRow();
                if (row != null) sendRow(HubAction.COMPANY_ROLE, row.num(0) == WORKER ? MANAGER : WORKER, 0L);
            });
            this.first = field(this.first, "wage", 8, 180, 62, 10);
            this.secondary = add("set_wage", 74, 180, 62, () -> {
                long wage = amount(this.first);
                if (wage >= 0L) sendRow(HubAction.COMPANY_WAGE, wage, 0L);
            });
            this.strong = add("hand_over", 150, 180, 98, () -> pressRow("hand", HubAction.COMPANY_HAND_OVER));
        }
        if (role() >= MANAGER)
            this.removeButton = add("remove", 150, role() >= OWNER ? 198 : 162, 98, () -> pressRow("remove",
                    HubAction.COMPANY_REMOVE));
        if (header(CompanyPages.OWNER_AWAY) == 1L && role() < OWNER && header(CompanyPages.VOTE_LEFT) == 0L
                && (role() >= MANAGER || header(CompanyPages.MY_SHARES) > 0L))
            this.vote = add("call_vote", 150, 180, 98, () -> pressRow("vote", HubAction.COMPANY_CALL_VOTE));
    }

    private void pressRow(String what, HubAction action) {
        HubPage.Row row = selectedRow();
        if (row != null) press(what + "|" + row.id(), () -> sendRow(action, 0L, 0L));
    }

    private void initInvite() {
        pageButtons(8, 138);
        this.secondary = add("withdraw", 150, 138, 98, () -> sendRow(HubAction.COMPANY_WITHDRAW, 0L, 0L));
        this.first = field(this.first, "player", 8, 158, 126, 16);
        if (role() >= OWNER) {
            this.screen.button(Component.translatable(K + (this.asManager ? "as_manager" : "as_worker")),
                    K + "as.tooltip", 138, 158, 110, 14, () -> {
                        this.asManager = !this.asManager;
                        this.screen.rebuild();
                    });
            if (header(CompanyPages.FOUNDING) == 1L)
                this.screen.button(Component.translatable(K + (this.asFounder ? "founder_yes" : "founder_no")),
                        K + "founder.tooltip", 138, 176, 110, 14, () -> {
                            this.asFounder = !this.asFounder;
                            this.screen.rebuild();
                        });
            else this.asFounder = false;
        } else {
            this.asManager = false;
            this.asFounder = false;
        }
        this.primary = add("send_invite", 8, 176, 126, () -> {
            HubPage.Row row = selectedRow();
            long role = this.asManager ? MANAGER : WORKER;
            long founder = this.asFounder ? 1L : 0L;
            String typed = value(this.first);
            if (!typed.isEmpty()) send(HubAction.COMPANY_INVITE, role, founder, typed);
            else if (row != null && CompanyPages.ROW_ONLINE.equals(row.title()))
                sendRow(HubAction.COMPANY_INVITE, role, founder);
        });
    }

    /** The three buttons that step through a logo's symbol and colours, and the picture's place beside them. */
    private void logoButtons(int y) {
        add("symbol", 30, y, 52, () -> logo(new CompanyLogo(this.logo.symbol() + 1, this.logo.colour(), this.logo.back())));
        add("colour", 86, y, 52, () -> logo(new CompanyLogo(this.logo.symbol(), this.logo.colour() + 1, this.logo.back())));
        add("back", 142, y, 50, () -> logo(new CompanyLogo(this.logo.symbol(), this.logo.colour(), this.logo.back() + 1)));
    }

    private void logo(CompanyLogo next) {
        this.logo = next;
        this.logoTouched = true;
    }

    private void initManage() {
        this.first = field(this.first, "name", 8, 38, 126, CompanyNames.MAX);
        add("rename", 138, 38, 54, () -> {
            String name = value(this.first);
            if (!name.isEmpty()) send(HubAction.COMPANY_RENAME, 0L, 0L, name);
        });
        logoButtons(57);
        add("set_logo", 196, 57, 52, () -> {
            send(HubAction.COMPANY_LOGO, this.logo.packed(), 0L, "");
            this.logoTouched = false;
        });
        this.second = field(this.second, "worker_items", 8, 90, 70, 7);
        this.third = field(this.third, "manager_credits", 82, 90, 86, 10);
        this.primary = add("set_limits", 172, 90, 76, () -> {
            long items = value(this.second).isEmpty() ? header(CompanyPages.WORKER_ITEMS) : amount(this.second);
            long credits = value(this.third).isEmpty() ? header(CompanyPages.MANAGER_CREDITS) : amount(this.third);
            if (items >= 0L && credits >= 0L) send(HubAction.COMPANY_LIMITS, items, credits, "");
        });
        this.fourth = field(this.fourth, "share_amount", 8, 126, 86, 13);
        this.secondary = add("share", 98, 126, 94, () -> {
            long credits = number(this.fourth);
            if (credits > 0L) press("share|" + credits, () -> send(HubAction.COMPANY_SHARE, credits, 0L, ""));
        });
        this.strong = add("close", 8, 166, 110, () -> press("close", () -> send(HubAction.COMPANY_CLOSE, 0L, 0L, "")));
    }

    private void initFound() {
        this.first = field(this.first, "name", 8, 76, 126, CompanyNames.MAX);
        logoButtons(97);
        this.second = field(this.second, "capital", 8, 120, 90, 13);
        this.primary = add("found_it", 8, 166, 110, () -> {
            String name = value(this.first);
            long capital = number(this.second);
            if (!name.isEmpty() && capital > 0L)
                press(foundKey(), () -> send(HubAction.COMPANY_FOUND, capital, this.logo.packed(), name));
        });
    }

    private String foundKey() { return "found|" + value(this.first) + "|" + value(this.second); }

    // --- each tick ---------------------------------------------------------------------------

    @Override
    void tick() {
        HubPage.Row row = selectedRow();
        String id = row == null ? "" : String.valueOf(row.id());
        switch (view()) {
            case HOME -> {
                if (this.primary == null) return;
                boolean founder = founderInvite(row);
                String what = "accept|" + id + "|" + (founder ? number(this.first) : 0L);
                if (!this.armedFor.isEmpty() && !armed(what)) disarm();
                show(this.first, founder);
                this.primary.active = row != null && (!founder || number(this.first) > 0L);
                label(this.primary, K + (invite(row) ? "accept" : "open"), armed(what));
                this.secondary.active = invite(row);
            }
            case OVERVIEW -> {
                if (this.primary == null) return;
                String what = "pay|" + number(this.first);
                if (!this.armedFor.isEmpty() && !armed(what) && !armed("leave")) disarm();
                this.primary.active = number(this.first) > 0L;
                label(this.primary, K + "pay_in", armed(what));
                label(this.secondary, K + "leave", armed("leave"));
            }
            case STAFF -> {
                if (!this.armedFor.isEmpty() && (row == null || !this.armedFor.endsWith(id))) disarm();
                boolean other = row != null && row.num(0) != OWNER;
                if (this.primary != null) {
                    this.primary.active = other;
                    this.primary.setMessage(Component.translatable(K + (row != null && row.num(0) == MANAGER ? "make_worker"
                            : "make_manager")));
                    this.secondary.active = row != null && amount(this.first) >= 0L;
                    this.strong.active = other;
                    label(this.strong, K + "hand_over", armed("hand|" + id));
                }
                if (this.removeButton != null) {
                    this.removeButton.active = other && !row.flag(CompanyPages.FLAG_SELF)
                            && (role() >= OWNER || row.num(0) == WORKER);
                    label(this.removeButton, K + "remove", armed("remove|" + id));
                }
                if (this.vote != null) {
                    this.vote.active = other;
                    label(this.vote, K + "call_vote", armed("vote|" + id));
                }
            }
            case INVITE -> {
                if (this.primary == null) return;
                boolean online = row != null && CompanyPages.ROW_ONLINE.equals(row.title());
                this.primary.active = online || !value(this.first).isEmpty();
                this.secondary.active = row != null && !online;
            }
            case MANAGE -> {
                if (this.secondary == null) return;
                String what = "share|" + number(this.fourth);
                if (!this.armedFor.isEmpty() && !armed(what) && !armed("close")) disarm();
                this.secondary.active = number(this.fourth) > 0L;
                label(this.secondary, K + "share", armed(what));
                label(this.strong, K + "close", armed("close"));
            }
            case SHARES -> tickShares();
            case FOUND -> {
                if (this.primary == null) return;
                if (!this.armedFor.isEmpty() && !armed(foundKey())) disarm();
                this.primary.active = !value(this.first).isEmpty() && number(this.second) > 0L;
                label(this.primary, K + "found_it", armed(foundKey()));
            }
            default -> { }
        }
    }

    private static void show(EditBox box, boolean shown) {
        if (box == null) return;
        //? if >=26.4 {
        box.setVisible(shown);
        //?} else {
        /*box.visible = shown;
        *///?}
    }

    // --- drawing -----------------------------------------------------------------------------

    private static Component role(long role) {
        return Component.translatable("gui.neroeconomy.company.role."
                + (role == OWNER ? "owner" : role == MANAGER ? "manager" : role == WORKER ? "worker" : "shareholder"));
    }

    @Override
    void draw(GuiGraphicsExtractor g) {
        if (shut()) {
            this.screen.wrapped(g, Component.translatable(K + "paused"), 8, 24, 240, EconomyHubScreen.WARNING);
            return;
        }
        switch (view()) {
            case HOME -> drawHome(g);
            case OVERVIEW -> drawOverview(g);
            case STAFF -> drawStaff(g);
            case INVITE -> drawInvite(g);
            case BOOKS -> drawBooks(g);
            case SHARES -> drawShares(g);
            case MANAGE -> drawManage(g);
            case FOUND -> drawFound(g);
            default -> { }
        }
    }

    private void drawHome(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        int top = header(CompanyPages.COMPANIES) > 0L ? 38 : 22;
        s.wrapped(g, Component.translatable(K + "about"), 8, top, 240, TexturedContainerScreen.SUBTLE);
        drawRows(g, K + "none", (row, y) -> {
            picture(g, row.num(0), 12, y + 3, 1);
            boolean invited = invite(row);
            Component right = invited ? Component.translatable(K + "invite_left", role(row.num(1)), timeLeft(row.num(2)))
                    : row.flag(CompanyPages.FLAG_ACTING) ? Component.translatable(K + "acting", role(row.num(1)))
                    : role(row.num(1));
            int width = s.width(right);
            s.textRight(g, right, 246, y + 4, invited ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
            s.text(g, named(row.arg(0)), 26, y + 4, 214 - width, row.id().equals(this.selected)
                    ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE);
        });
        HubPage.Row row = selectedRow();
        // A founder's invitation has the field for their credits right behind the page number.
        if (founderInvite(row)) drawPageTextShort(g, 54, 185);
        else drawPageText(g, 54, 185);
        if (founderInvite(row)) s.wrapped(g, Component.translatable(K + "founder_hint", header(CompanyPages.MIN_CAPITAL)),
                122, 200, 50, TexturedContainerScreen.SUBTLE);
        if (header(CompanyPages.AT_REGISTRY) != 1L)
            s.wrapped(g, Component.translatable(K + "at_registry"), 8, 202, 160, TexturedContainerScreen.SUBTLE);
    }

    private static Component left(long amount) {
        return amount < 0L ? Component.translatable(K + "no_limit") : Component.literal(String.valueOf(amount));
    }

    private void drawOverview(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        picture(g, header(CompanyPages.LOGO), 8, 38, 2);
        s.text(g, named(this.page.key(CompanyPages.NAME)), 30, 38, 218, TexturedContainerScreen.TITLE);
        s.text(g, Component.translatable(K + "your_role", role(role())), 30, 48, 218, TexturedContainerScreen.SUBTLE);
        long owed = header(CompanyPages.OWED);
        if (investor()) {
            readout(g, S + "last", credits(header(SharePages.LAST)), 8, 62, 116, TexturedContainerScreen.CREDIT);
            readout(g, S + "worth", credits(header(SharePages.WORTH)), 8, 73, 116, TexturedContainerScreen.CREDIT);
            readout(g, S + "total", Component.literal(String.valueOf(header(SharePages.TOTAL))), 8, 84, 116,
                    TexturedContainerScreen.TITLE);
        } else {
            readout(g, K + "balance", credits(header(CompanyPages.BALANCE)), 8, 62, 116, TexturedContainerScreen.CREDIT);
            readout(g, K + "owed", credits(owed), 8, 73, 116,
                    owed > 0L ? EconomyHubScreen.WARNING : TexturedContainerScreen.TITLE);
            readout(g, K + "staff", Component.literal(header(CompanyPages.STAFF) + "/" + header(CompanyPages.MAX_STAFF)),
                    8, 84, 116, TexturedContainerScreen.TITLE);
        }
        readout(g, K + "shares", Component.literal(String.valueOf(header(CompanyPages.MY_SHARES))), 8, 95, 116,
                TexturedContainerScreen.TITLE);
        if (role() > 0) {
            readout(g, K + "my_wage", credits(header(CompanyPages.MY_WAGE)), 134, 62, 114, TexturedContainerScreen.TITLE);
            readout(g, K + "my_owed", credits(header(CompanyPages.MY_OWED)), 134, 73, 114,
                    header(CompanyPages.MY_OWED) > 0L ? EconomyHubScreen.WARNING : TexturedContainerScreen.TITLE);
            readout(g, K + "items_left", left(header(CompanyPages.ITEMS_LEFT)), 134, 84, 114, TexturedContainerScreen.TITLE);
            if (role() >= MANAGER) readout(g, K + "credits_left", left(header(CompanyPages.CREDITS_LEFT)), 134, 95, 114,
                    TexturedContainerScreen.TITLE);
        }
        if (header(CompanyPages.VOTE_LEFT) > 0L)
            drawVote(g, candidate(), 8, 107, 172);
        else if (header(CompanyPages.OWNER_AWAY) == 1L)
            s.wrapped(g, Component.translatable(K + "owner_away"), 8, 108, 240, EconomyHubScreen.WARNING);
        if (role() == 0) {
            s.wrapped(g, Component.translatable(K + (investor() ? "investor_hint" : "shareholder_hint")), 8, 130, 240,
                    TexturedContainerScreen.SUBTLE);
            return;
        }
        Component line = armed("leave") ? Component.translatable(K + "confirm_leave")
                : armed("pay|" + number(this.first)) ? Component.translatable(K + "confirm_pay_in", number(this.first))
                : Component.translatable(header(CompanyPages.ACTING) == 1L ? K + "acting_hint" : K + "act_hint");
        s.wrapped(g, line, 8, 168, 240, this.armedFor.isEmpty() ? TexturedContainerScreen.SUBTLE
                : EconomyHubScreen.WARNING);
    }

    private void drawStaff(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        drawRows(g, K + "none", (row, y) -> {
            s.fill(g, 11, y + 3, 4, 4, row.flag(CompanyPages.FLAG_ONLINE) ? EconomyHubScreen.GOOD : 0xFF5A6470);
            Component wage = Component.translatable(K + "wage_day", row.num(1));
            int width = s.width(wage);
            s.textRight(g, wage, 246, y + 1, TexturedContainerScreen.CREDIT);
            s.text(g, nameOf(row), 20, y + 1, 220 - width, row.id().equals(this.selected)
                    ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE);
            s.text(g, role(row.num(0)), 20, y + 10, 60, TexturedContainerScreen.SUBTLE);
            s.text(g, Component.translatable(K + "row_shares", row.num(2)), 84, y + 10, 70,
                    TexturedContainerScreen.SUBTLE);
            if (row.num(3) > 0L) s.textRight(g, Component.translatable(K + "row_owed", row.num(3)), 246, y + 10,
                    EconomyHubScreen.WARNING);
        });
        drawPageText(g, 54, 165);
        String id = selectedRow() == null ? "" : String.valueOf(selectedRow().id());
        String key = armed("hand|" + id) ? listed() ? "confirm_hand_over_vote" : "confirm_hand_over" : armed("remove|" + id) ? "confirm_remove"
                : armed("vote|" + id) ? "confirm_vote" : "";
        if (!key.isEmpty()) s.wrapped(g, Component.translatable(K + key), 8, role() >= OWNER ? 197 : 180, 138,
                EconomyHubScreen.WARNING);
        else if (role() >= OWNER) s.wrapped(g, Component.translatable(K + "wage_hint", header(CompanyPages.WAGE_CAP)), 8,
                197, 138, TexturedContainerScreen.SUBTLE);
    }

    /** A player's name as the server looked it up, or a plain word when it knows none. */
    private static Component nameOf(HubPage.Row row) {
        return row.arg(0).isEmpty() ? Component.translatable(K + "unknown_player") : named(row.arg(0));
    }

    private void drawInvite(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        drawRows(g, K + "nobody_online", (row, y) -> {
            boolean online = CompanyPages.ROW_ONLINE.equals(row.title());
            Component right = online ? Component.translatable(K + "online")
                    : Component.translatable(row.flag(CompanyPages.FLAG_FOUNDER) ? K + "invited_founder" : K + "invited",
                            role(row.num(0)), timeLeft(row.num(1)));
            int width = s.width(right);
            s.textRight(g, right, 246, y + 4, online ? EconomyHubScreen.GOOD : TexturedContainerScreen.SUBTLE);
            s.text(g, nameOf(row), 12, y + 4, 228 - width, row.id().equals(this.selected)
                    ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE);
        });
        drawPageText(g, 54, 141);
        s.wrapped(g, Component.translatable(this.asFounder ? K + "invite_founder_hint" : K + "invite_hint"), 8, 196, 240,
                TexturedContainerScreen.SUBTLE);
    }

    private static Component day(long ago) {
        return ago <= 0L ? Component.translatable(K + "today") : Component.translatable(K + "days_ago", ago);
    }

    private void drawBooks(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        long[] series = this.page.series();
        long most = 1L;
        if (series != null) for (long value : series) most = Math.max(most, value);
        s.fill(g, 8, 38, 240, 42, 0x40000000);
        if (series != null) for (int index = 0; index < series.length; index++) {
            int height = (int) Math.round(series[index] * 40.0D / most);
            if (series[index] > 0L && height < 1) height = 1;
            s.fill(g, 9 + index / 2 * 8 + index % 2 * 3, 79 - height, 3, height,
                    index % 2 == 0 ? EconomyHubScreen.GOOD : EconomyHubScreen.BAD);
        }
        s.fill(g, 8, 79, 240, 1, TexturedContainerScreen.SUBTLE);
        s.fill(g, 8, 84, 5, 5, EconomyHubScreen.GOOD);
        s.text(g, Component.translatable(K + "legend_in"), 16, 83, 60, TexturedContainerScreen.SUBTLE);
        s.fill(g, 80, 84, 5, 5, EconomyHubScreen.BAD);
        s.text(g, Component.translatable(K + "legend_out"), 88, 83, 60, TexturedContainerScreen.SUBTLE);
        s.textRight(g, Component.translatable(K + "last_days"), 248, 83, TexturedContainerScreen.SUBTLE);
        String[] heads = { "col_day", "col_income", "col_wages", "col_costs", "col_profit" };
        for (int column = 0; column < heads.length; column++) {
            Component head = Component.translatable(K + heads[column]);
            if (column == 0) s.text(g, head, 10, 97, 50, TexturedContainerScreen.SUBTLE);
            else s.textRight(g, head, 54 + column * 48, 97, TexturedContainerScreen.SUBTLE);
        }
        drawRows(g, K + "no_books", (row, y) -> {
            s.text(g, day(row.num(0)), 10, y + 1, 56, TexturedContainerScreen.TITLE);
            for (int column = 1; column <= 4; column++) s.textRight(g, Component.literal(String.valueOf(row.num(column))),
                    54 + column * 48, y + 1, column == 4 ? profitColour(row.num(4)) : TexturedContainerScreen.TITLE);
        });
        drawPageText(g, 54, 183);
        long profit = header(CompanyPages.INCOME) - header(CompanyPages.WAGES) - header(CompanyPages.COSTS);
        s.text(g, Component.translatable(K + "total_first", header(CompanyPages.INCOME), header(CompanyPages.WAGES),
                header(CompanyPages.COSTS)), 8, 199, 240, TexturedContainerScreen.SUBTLE);
        s.text(g, Component.translatable(K + "total_second", profit, header(CompanyPages.SHARED)), 8, 210, 240,
                profitColour(profit));
    }

    private static int profitColour(long profit) {
        return profit < 0L ? EconomyHubScreen.BAD : profit > 0L ? EconomyHubScreen.GOOD : TexturedContainerScreen.TITLE;
    }

    private void drawManage(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        picture(g, this.logo.packed(), 8, 56, 2);
        s.text(g, Component.translatable(K + "limits_now", header(CompanyPages.WORKER_ITEMS),
                header(CompanyPages.MANAGER_CREDITS)), 8, 79, 240, TexturedContainerScreen.SUBTLE);
        s.text(g, Component.translatable(K + "free", header(CompanyPages.FREE)), 8, 115, 240,
                TexturedContainerScreen.SUBTLE);
        if (armed("share|" + number(this.fourth))) s.wrapped(g, Component.translatable(K + "confirm_share",
                number(this.fourth)), 8, 143, 240, EconomyHubScreen.WARNING);
        else s.wrapped(g, Component.translatable(K + "share_hint"), 8, 143, 240, TexturedContainerScreen.SUBTLE);
        // With no shares left there is nobody to vote: the owner closes the company like any other.
        boolean asks = listed() && header(SharePages.TOTAL) > 0L;
        s.wrapped(g, Component.translatable(K + (armed("close") ? "confirm_close" : "close_hint")
                + (asks ? "_vote" : "")), 8, 184, 240,
                armed("close") ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
    }

    private void drawFound(GuiGraphicsExtractor g) {
        EconomyHubScreen s = this.screen;
        long fee = header(CompanyPages.FEE);
        s.wrapped(g, Component.translatable(K + "found_about", fee, header(CompanyPages.MIN_CAPITAL)), 8, 38, 240,
                TexturedContainerScreen.SUBTLE);
        picture(g, this.logo.packed(), 8, 96, 2);
        long capital = Math.max(0L, number(this.second));
        s.text(g, Component.translatable(K + "found_total", capital + fee, fee), 8, 138, 240,
                TexturedContainerScreen.TITLE);
        // Any other page has no such number: no line is better than a wrong one.
        if (this.page.numbers().containsKey(CompanyPages.SPENDABLE)) {
            long have = header(CompanyPages.SPENDABLE);
            s.text(g, Component.translatable(K + "found_have", have), 8, 149, 240, have < capital + fee
                    ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
        }
        s.wrapped(g, Component.translatable(armed(foundKey()) ? K + "confirm_found" : K + "found_hint", capital + fee), 8,
                184, 240, armed(foundKey()) ? EconomyHubScreen.WARNING : TexturedContainerScreen.SUBTLE);
    }

    @Override
    Component tooltipAt(int x, int y) {
        if (view() == CompanyView.SHARES) {
            Component shown = sharesTooltip(x, y);
            if (shown != null) return shown;
        }
        if (view() == CompanyView.OVERVIEW) {
            Component shown = voteTooltip(candidate(), x, y);
            if (shown != null) return shown;
        }
        if (view() == CompanyView.OVERVIEW && role() >= 0 && y >= 62 && y < 106 && company()) {
            int line = (y - 62) / 11;
            if (x >= 8 && x < 126 && investor() && line < 3) return Component.translatable(S
                    + (line == 0 ? "last" : line == 1 ? "worth" : "total") + ".tooltip");
            if (x >= 8 && x < 126) return Component.translatable(K + switch (line) {
                case 0 -> "balance.tooltip";
                case 1 -> "owed.tooltip";
                case 2 -> "staff.tooltip";
                default -> "shares.tooltip";
            });
            if (role() > 0 && x >= 134 && x < 248) return Component.translatable(K + switch (line) {
                case 0 -> "my_wage.tooltip";
                case 1 -> "my_owed.tooltip";
                case 2 -> "items_left.tooltip";
                default -> "credits_left.tooltip";
            });
        }
        HubPage.Row row = rowAt(x, y);
        if (row == null) return null;
        if (view() == CompanyView.SHARES) return orderTooltip(row);
        return Component.translatable(K + switch (view()) {
            case STAFF -> "row.staff.tooltip";
            case INVITE -> CompanyPages.ROW_ONLINE.equals(row.title()) ? "row.online.tooltip" : "row.invited.tooltip";
            case BOOKS -> "row.day.tooltip";
            default -> invite(row) ? "row.invite.tooltip" : "row.company.tooltip";
        });
    }
}
