package za.co.neroland.neroeconomy.gallery;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.economy.EconomySavedData;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.economy.LedgerPlan;
import za.co.neroland.neroeconomy.economy.TransactionType;
import za.co.neroland.neroeconomy.registry.ModBlocks;

/**
 * DEV ONLY: founds made-up companies in a new world, walks through the Company tab's Shares page and the player
 * companies of the Invest tab with the mouse, and screenshots each step. Run it with
 * {@code ./gradlew :fabric:26.4.1:captureCompanies}; it does nothing unless that task sets
 * {@code neroland.company.capture}, and its source set is never part of the release jar.
 */
@SuppressWarnings("UnstableApiUsage")
public final class CompanyScreensClientGameTest implements FabricClientGameTest {
    private static final String LOG = "[company-capture] ";
    /** The hub's whole width and height, the width of its column of tabs, and the GUI scale of the pictures. */
    private static final int PANEL_W = 280;
    private static final int PANEL_H = 224;
    private static final int TAB_W = 24;
    private static final int SCALE = 4;
    private static final UUID BEA = new UUID(0xE0L, 2L);
    private static final UUID CAL = new UUID(0xE0L, 3L);
    private static final UUID DOT = new UUID(0xE0L, 4L);
    private static final UUID EVE = new UUID(0xE0L, 5L);
    private static final UUID FAY = new UUID(0xE0L, 6L);
    private static final UUID GUS = new UUID(0xE0L, 7L);
    private static final UUID HAL = new UUID(0xE0L, 8L);
    /** Income, wages and costs of the company's last days, the oldest first. */
    private static final long[][] DAYS = {{1_240, 850, 90}, {1_930, 1_000, 260}, {1_480, 850, 310}, {2_610, 1_150, 840},
        {3_120, 1_150, 280}, {2_540, 1_000, 190}, {2_890, 1_150, 120}, {1_160, 700, 60}};

    private Path out;
    private int index;

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.company.capture")) return; // another run of this source set
        String dir = System.getProperty("neroland.company.outDir");
        out = dir == null || dir.isBlank() ? FabricLoader.getInstance().getGameDir().resolve("screenshots") : Path.of(dir);
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(mc -> mc.options.guiScale().set(SCALE));
        try (TestSingleplayerContext game = context.worldBuilder().create()) {
            context.waitTicks(40);
            UUID me = context.computeOnClient(mc -> mc.player.getUUID());
            game.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayer(me);
                player.level().setBlockAndUpdate(player.blockPosition().east(2),
                        ModBlocks.EXCHANGE_TERMINAL.get().defaultBlockState());
            });
            context.waitTicks(10);
            UUID mine = game.getServer().computeOnServer(server -> company(server, me));

            hub(context, "company");
            shot(context, "list");
            at(context, 50, 27); // Info
            shot(context, "overview");
            at(context, 76, 27); // Staff
            shot(context, "staff");
            at(context, 112, 27); // Books
            shot(context, "books");
            at(context, 150, 27); // Shares
            shot(context, "not_ready");
            game.getServer().runOnServer(server -> sales(server, mine, 5_000L, 2));
            hub(context, "company");
            at(context, 150, 27);
            shot(context, "ready");
            type(context, 30, 130, "500");
            type(context, 110, 130, "20");
            shot(context, "list_form");
            at(context, 200, 130);
            shot(context, "list_confirm");
            at(context, 200, 130);
            shot(context, "listed");
            game.getServer().runOnServer(server -> trades(server, mine));
            context.waitTicks(30);
            shot(context, "listed_traded");
            type(context, 30, 114, "100");
            type(context, 95, 114, "21");
            at(context, 160, 114);
            shot(context, "issue_confirm");
            at(context, 160, 114);
            shot(context, "vote");
            at(context, 60, 173);
            shot(context, "order_picked");
            at(context, 199, 91); // Yes
            shot(context, "voted");
            at(context, 50, 27);
            shot(context, "overview_vote");
            at(context, 190, 27);
            shot(context, "invite");
            at(context, 228, 27);
            shot(context, "manage");
            at(context, 76, 27);
            shot(context, "staff_listed");

            hub(context, "invest");
            shot(context, "invest");
            at(context, 198, 41);
            shot(context, "players");
            at(context, 100, 72);
            shot(context, "players_picked");
            at(context, 200, 187);
            shot(context, "trade");
            type(context, 30, 126, "10");
            type(context, 95, 126, "29");
            shot(context, "trade_typed");
            at(context, 160, 126);
            shot(context, "trade_confirm");
            at(context, 160, 126);
            shot(context, "trade_bought");
            at(context, 60, 172);
            shot(context, "trade_order");
            game.getServer().runOnServer(CompanyScreensClientGameTest::otherVote);
            context.waitTicks(60);
            shot(context, "trade_vote");
            at(context, 220, 40);
            shot(context, "players_vote");
            context.runOnClient(mc -> mc.player.closeContainer());
        }
        System.out.println(LOG + "finished");
    }

    // --- the world behind the pictures -----------------------------------------------------------

    private static long now() { return NeroEconomyCommon.CURRENCY_PROVIDER.now(); }

    private static void must(CompanyResult result) {
        if (result != CompanyResult.OK) throw new AssertionError("the scene could not be set up: " + result);
    }

    private static void give(MinecraftServer server, UUID player, long credits) {
        EconomySavedData.get(server).deposit(new PlayerAccountId(player), NeroEconomyCommon.CREDITS, credits,
                TransactionType.ADMIN_GRANT);
    }

    private static UUID found(MinecraftServer server, UUID owner, String name, CompanyLogo logo, long capital, int daysAgo) {
        var founded = EconomyStore.get(server).companies().found(owner, name, logo, capital, CompanyWork.rules(),
                UUID.randomUUID(), now() - daysAgo * CompanyRules.DAY);
        must(founded.result());
        return founded.company().id();
    }

    /** The viewer's own company with a second founder, sixteen days old and not yet sold enough. */
    private static UUID company(MinecraftServer server, UUID me) {
        for (UUID player : new UUID[] { me, BEA, CAL, DOT, EVE }) give(server, player, 60_000L);
        UUID id = found(server, me, "Copper & Crumbs", CompanyLogo.unpack(0x0B0408), 12_000L, 16);
        var companies = EconomyStore.get(server).companies();
        long then = now() - 16 * CompanyRules.DAY;
        must(companies.invite(id, me, BEA, CompanyRole.MANAGER, true, CompanyWork.rules(), then));
        must(companies.accept(id, BEA, 6_000L, CompanyWork.rules(), then));
        staff(server, id, me, then);
        books(server, id);
        sales(server, id, 6_200L, 3);
        // Two companies of other players that are on the market already.
        UUID owls = found(server, CAL, "Night Owl Farms", CompanyLogo.unpack(0x070409), 20_000L, 40);
        list(server, owls, CAL, 400, 30L, me, 25);
        UUID rails = found(server, DOT, "Redstone & Rails Ltd", CompanyLogo.unpack(0x050E02), 9_000L, 30);
        list(server, rails, DOT, 200, 14L, EVE, 3);
        ShareMarket market = EconomyStore.get(server).shareMarket();
        must(market.placeBuy(owls, EVE, 40, 27L, now()));
        must(market.placeBuy(owls, DOT, 15, 26L, now()));
        must(market.placeBuy(owls, EVE, 60, 30L, now()));
        must(market.placeSell(owls, EVE, 20, 33L, now()));
        return id;
    }

    /** Names for the made-up players, three more people on the staff, and a wage for everybody. */
    private static void staff(MinecraftServer server, UUID company, UUID me, long then) {
        var companies = EconomyStore.get(server).companies();
        Map<UUID, String> names = Map.of(BEA, "Joss", FAY, "Bramble", GUS, "Oona", HAL, "Tavi");
        names.forEach((id, name) -> server.services().nameToIdCache().add(new NameAndId(id, name)));
        for (UUID player : new UUID[] {FAY, GUS, HAL}) {
            must(companies.invite(company, me, player, player == FAY ? CompanyRole.MANAGER : CompanyRole.WORKER, false,
                    CompanyWork.rules(), then));
            must(companies.accept(company, player, 0L, CompanyWork.rules(), then));
        }
        must(companies.setWage(company, me, me, 400L, CompanyWork.rules()));
        must(companies.setWage(company, me, BEA, 300L, CompanyWork.rules()));
        must(companies.setWage(company, me, FAY, 300L, CompanyWork.rules()));
        must(companies.setWage(company, me, GUS, 150L, CompanyWork.rules()));
        must(companies.setWage(company, me, HAL, 150L, CompanyWork.rules()));
    }

    /** Writes the company's books for the last days. No credits move. */
    private static void books(MinecraftServer server, UUID company) {
        var companies = EconomyStore.get(server).companies();
        var account = new CompanyAccountId(company);
        var other = new PlayerAccountId(EVE);
        for (int i = 0; i < DAYS.length; i++) {
            long then = now() - (DAYS.length - 1 - i) * CompanyRules.DAY;
            companies.onLedger(LedgerPlan.of(other, account, DAYS[i][0], TransactionType.SHOP_PURCHASE), then);
            companies.onLedger(LedgerPlan.of(account, other, DAYS[i][1], TransactionType.COMPANY_WAGE), then);
            companies.onLedger(LedgerPlan.of(account, other, DAYS[i][2], TransactionType.SHOP_PURCHASE), then);
        }
    }

    private static void list(MinecraftServer server, UUID id, UUID owner, int shares, long price, UUID buyer, int bought) {
        sales(server, id, 10_000L, 5);
        ShareMarket market = EconomyStore.get(server).shareMarket();
        must(market.list(id, owner, shares, price, now()));
        must(market.placeBuy(id, buyer, bought, price, now()));
    }

    private static void sales(MinecraftServer server, UUID company, long credits, int customers) {
        for (int one = 0; one < customers; one++) EconomyStore.get(server).shareMarket().sold(new CompanyAccountId(company),
                new PlayerAccountId(new UUID(0xC0L + credits, one)), credits / customers + 1L);
    }

    private static void trades(MinecraftServer server, UUID company) {
        ShareMarket market = EconomyStore.get(server).shareMarket();
        must(market.placeBuy(company, CAL, 120, 20L, now()));
        must(market.placeBuy(company, EVE, 35, 18L, now()));
        must(market.placeSell(company, CAL, 30, 23L, now()));
    }

    /** The other company asks its shareholders, the viewer among them, for new shares. */
    private static void otherVote(MinecraftServer server) {
        var companies = EconomyStore.get(server).companies();
        for (UUID id : EconomyStore.get(server).shareMarket().listed())
            if (companies.get(id).owner().equals(CAL))
                must(companies.callIssueVote(id, CAL, 150, 31L, CompanyWork.rules(), now()));
    }

    // --- the hub -----------------------------------------------------------------------------------

    private static void hub(ClientGameTestContext context, String tab) {
        context.runOnClient(mc -> {
            if (mc.gui.screen() != null) mc.player.closeContainer();
        });
        context.waitTicks(5);
        context.runOnClient(mc -> mc.player.connection.sendCommand("neroeconomy hub " + tab));
        context.waitFor(mc -> mc.gui.screen() != null, 100);
        context.waitTicks(20);
    }

    /** Clicks a place inside the hub's page. */
    private static void at(ClientGameTestContext context, int x, int y) {
        context.runOnClient(mc -> {
            Screen screen = mc.gui.screen();
            MouseButtonEvent click = new MouseButtonEvent((screen.width - PANEL_W) / 2 + TAB_W + x,
                    (screen.height - PANEL_H) / 2 + y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
            screen.mouseClicked(click, false);
            screen.mouseReleased(click);
        });
        context.waitTicks(12);
    }

    /** Clicks a box and types into it, as a player would. */
    private static void type(ClientGameTestContext context, int x, int y, String text) {
        at(context, x, y);
        context.runOnClient(mc -> {
            if (mc.gui.screen().getFocused() instanceof EditBox box) box.setValue("");
            for (char one : text.toCharArray()) mc.gui.screen().charTyped(new CharacterEvent(one));
        });
        context.waitTicks(4);
    }

    private void shot(ClientGameTestContext context, String name) {
        context.getInput().setCursorPos(2, 2); // no tooltip in the picture
        context.waitTicks(2);
        context.takeScreenshot(TestScreenshotOptions.of(String.format("%02d_%s", index++, name)).disableCounterPrefix()
                .withSize(1920, 1080).withDestinationDir(out));
        System.out.println(LOG + "wrote " + name);
    }
}
