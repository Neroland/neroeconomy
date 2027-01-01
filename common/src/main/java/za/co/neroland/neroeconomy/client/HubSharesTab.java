package za.co.neroland.neroeconomy.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import za.co.neroland.neroeconomy.hub.HubAction;
import za.co.neroland.neroeconomy.hub.HubPage;
import za.co.neroland.neroeconomy.hub.SharePages;

/**
 * What the Company and Invest tabs draw alike for companies on the stock market: a running vote with its
 * two buttons, the rows of open orders, and a number with its name.
 */
abstract class HubSharesTab extends HubTabView {
    protected static final String S = "gui.neroeconomy.hub.shares.";

    private int voteY = -1;

    HubSharesTab(EconomyHubScreen screen, HubIntents intents, HubPage page) {
        super(screen, intents, page);
    }

    protected boolean listed() { return header(SharePages.LISTED) == 1L; }

    protected boolean voting() { return header(SharePages.VOTE) > 0L; }

    protected static Component credits(long amount) { return Component.translatable("gui.neroeconomy.hub.credits", amount); }

    /** A company's or player's name as the server sent it; the demo's made-up names are lang keys. */
    protected static Component named(String name) {
        return name.startsWith("gui.neroeconomy.hub.demo.") ? Component.translatable(name) : Component.literal(name);
    }

    protected void picture(GuiGraphicsExtractor g, long packed, int x, int y, int scale) {
        CompanyLogoArt.draw(g, (int) packed, this.screen.bodyLeft() + x, this.screen.bodyTop() + y, scale);
    }

    /** A name on the left and its number on the right, which always keeps its full width. */
    protected void readout(GuiGraphicsExtractor g, String key, Component value, int x, int y, int w, int colour) {
        int width = this.screen.width(value);
        this.screen.text(g, Component.translatable(key), x, y, w - width - 4, TexturedContainerScreen.SUBTLE);
        this.screen.textRight(g, value, x + w, y, colour);
    }

    /** Shares times price, or -1 when either box holds no number or it is more than anybody can have. */
    protected static long total(EditBox shares, EditBox price) {
        long count = number(shares);
        long each = number(price);
        return count < 1L || each < 1L || count > Integer.MAX_VALUE || each > Integer.MAX_VALUE ? -1L : count * each;
    }

    // --- a running vote ----------------------------------------------------------------------

    /** The Yes and No buttons of a running vote; the viewer's own vote is the green or red one. */
    protected void voteButtons(HubAction action, int y) {
        voteButton(action, true, 184, y);
        voteButton(action, false, 218, y);
    }

    private void voteButton(HubAction action, boolean yes, int x, int y) {
        boolean chosen = header(SharePages.VOTE_MINE) == (yes ? 1L : 2L);
        Component word = Component.translatable(yes ? S + "vote_yes" : S + "vote_no");
        Button button = this.screen.button(chosen
                        ? word.copy().withStyle(yes ? ChatFormatting.GREEN : ChatFormatting.RED) : word,
                yes ? S + "vote_yes.tooltip" : S + "vote_no.tooltip", x, y, 30, 14,
                () -> this.intents.send(action, null, yes ? 1L : 0L, header(SharePages.VOTE_ID), ""));
        button.active = header(SharePages.PAUSED) != 1L;
    }

    /** What is voted on, and below it the count and the time left. {@code who} is empty when it may not be shown. */
    protected void drawVote(GuiGraphicsExtractor g, Component who, int x, int y, int w) {
        this.voteY = y;
        this.screen.text(g, question(who), x, y, w, EconomyHubScreen.WARNING);
        this.screen.text(g, Component.translatable(S + "vote_count", header(SharePages.VOTE_YES),
                header(SharePages.VOTE_NO), timeLeft(header(SharePages.VOTE_LEFT))), x, y + 10, w,
                TexturedContainerScreen.TITLE);
    }

    private Component question(Component who) {
        long kind = header(SharePages.VOTE);
        if (kind == SharePages.VOTE_ISSUE) return Component.translatable(S + "vote_issue",
                header(SharePages.VOTE_SHARES), header(SharePages.VOTE_PRICE));
        if (kind == SharePages.VOTE_CLOSE) return Component.translatable(S + "vote_close");
        return who.getString().isEmpty() ? Component.translatable(S + "vote_owner")
                : Component.translatable(S + "vote_owner_named", who);
    }

    /** The whole question for the tooltip, and what the viewer said so far; null away from the vote. */
    protected Component voteTooltip(Component who, int x, int y) {
        if (!voting() || this.voteY < 0 || x >= 180 || y < this.voteY || y >= this.voteY + 20) return null;
        long mine = header(SharePages.VOTE_MINE);
        return Component.translatable(S + (mine == 1L ? "vote.tooltip_yes" : mine == 2L ? "vote.tooltip_no"
                : "vote.tooltip"), question(who));
    }

    // --- open orders -------------------------------------------------------------------------

    protected static boolean order(HubPage.Row row) { return row != null && SharePages.ROW_ORDER.equals(row.title()); }

    /** One open order: what it is, and when it ends or that its price has to wait. */
    protected void drawOrder(GuiGraphicsExtractor g, HubPage.Row row, int top, int w) {
        boolean waiting = row.flag(SharePages.FLAG_WAITING);
        Component right = waiting ? Component.translatable(S + "waiting") : timeLeft(row.num(2));
        int width = this.screen.width(right);
        this.screen.textRight(g, right, this.listX + w - 2, top + 1, waiting ? EconomyHubScreen.WARNING
                : TexturedContainerScreen.SUBTLE);
        this.screen.text(g, Component.translatable(row.flag(SharePages.FLAG_BUY) ? S + "order_buy" : S + "order_sell",
                row.num(0), row.num(1)), this.listX + 4, top + 1, w - width - 10, row.id().equals(this.selected)
                        ? TexturedContainerScreen.SELECTED : TexturedContainerScreen.TITLE);
    }

    protected static Component orderTooltip(HubPage.Row row) {
        return Component.translatable(row.flag(SharePages.FLAG_WAITING) ? S + "order_waiting.tooltip" : S + "order.tooltip");
    }
}
