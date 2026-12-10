package za.co.neroland.neroeconomy.neoforge;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
//? if >=1.20.5 {
import net.neoforged.neoforge.client.event.ClientTickEvent;
//?} else {
/*import net.neoforged.neoforge.event.TickEvent;
*///?}
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
//? if >=1.20.4 <26.4 {
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
//?} else {
/*import net.minecraft.client.gui.screens.MenuScreens;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
*///?}
import net.neoforged.neoforge.common.NeoForge;

import za.co.neroland.neroeconomy.client.AutoTraderScreen;
import za.co.neroland.neroeconomy.client.DirectTradeScreen;
import za.co.neroland.neroeconomy.client.EconomyHubScreen;
import za.co.neroland.neroeconomy.client.GalleryCaptureHarness;
import za.co.neroland.neroeconomy.client.PlayerShopScreen;
import za.co.neroland.neroeconomy.client.VaultScreen;
import za.co.neroland.neroeconomy.client.handbook.HandbookScreen;
import za.co.neroland.neroeconomy.registry.ModMenuTypes;

final class NeoForgeClientSetup {
    private NeoForgeClientSetup() { }
    static void init(IEventBus bus) {
        bus.addListener(NeoForgeClientSetup::screens);
        // The Trader's Handbook: the item opens it on this client, and the book goes to and from its
        // demos, through the way this game version shows a screen.
        HandbookScreen.install(screen -> {
            //? if >=26.2 {
            Minecraft.getInstance().gui.setScreen(screen);
            //?} else {
            /*Minecraft.getInstance().setScreen(screen);
            *///?}
        });
        // The capture tooling exists in a development environment only; a release jar wires up
        // neither the tick hook nor the command.
        if (!GalleryCaptureHarness.available()) {
            return;
        }
        // Screenshot harness state machine — game-bus client tick (counterpart to Fabric's END_CLIENT_TICK).
        //? if >=1.20.5 {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> GalleryCaptureHarness.tick());
        //?} else {
        /*NeoForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) GalleryCaptureHarness.tick();
        });
        *///?}
        // Client-side /necgallery capture command tree (drives the local camera; separate dispatcher
        // from the server-side /neroeconomy gallery builder — a shared root would shadow it).
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent event) ->
                GalleryCaptureHarness.registerClientCommands(event.getDispatcher()));
    }
    //? if >=26.4 {
    /*// 26.4 keeps menu screens in a client registry, filled through RegisterEvent.
    private static void screens(net.neoforged.neoforge.registries.RegisterEvent event) {
        event.register(net.minecraft.client.core.registries.ClientRegistries.MENU_SCREEN, helper -> {
            screen(helper, ModMenuTypes.PLAYER_SHOP.get(), PlayerShopScreen::new);
            screen(helper, ModMenuTypes.VAULT.get(), VaultScreen::new);
            screen(helper, ModMenuTypes.DIRECT_TRADE.get(), DirectTradeScreen::new);
            screen(helper, ModMenuTypes.AUTO_TRADER.get(), AutoTraderScreen::new);
            screen(helper, ModMenuTypes.ECONOMY_HUB.get(), EconomyHubScreen::new);
        });
    }

    private static <M extends net.minecraft.world.inventory.AbstractContainerMenu,
            U extends net.minecraft.client.gui.screens.Screen & net.minecraft.client.gui.screens.inventory.MenuAccess<M>>
            void screen(net.neoforged.neoforge.registries.RegisterEvent.RegisterHelper<
                    net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<?, ?>> helper,
                    net.minecraft.world.inventory.MenuType<M> type,
                    net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<M, U> constructor) {
        helper.register(net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type), constructor);
    }
    *///?} else if >=1.20.4 {
    private static void screens(RegisterMenuScreensEvent event) {
        event.register(ModMenuTypes.PLAYER_SHOP.get(), PlayerShopScreen::new);
        event.register(ModMenuTypes.VAULT.get(), VaultScreen::new);
        event.register(ModMenuTypes.DIRECT_TRADE.get(), DirectTradeScreen::new);
        event.register(ModMenuTypes.AUTO_TRADER.get(), AutoTraderScreen::new);
        event.register(ModMenuTypes.ECONOMY_HUB.get(), EconomyHubScreen::new);
    }
    //?} else {
    /*private static void screens(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            MenuScreens.register(ModMenuTypes.PLAYER_SHOP.get(), PlayerShopScreen::new);
            MenuScreens.register(ModMenuTypes.VAULT.get(), VaultScreen::new);
            MenuScreens.register(ModMenuTypes.DIRECT_TRADE.get(), DirectTradeScreen::new);
            MenuScreens.register(ModMenuTypes.AUTO_TRADER.get(), AutoTraderScreen::new);
            MenuScreens.register(ModMenuTypes.ECONOMY_HUB.get(), EconomyHubScreen::new);
        });
    }
    *///?}
}
