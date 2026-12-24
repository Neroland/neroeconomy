package za.co.neroland.neroeconomy.gallery;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import za.co.neroland.nerolandcore.demo.DemoClient;
import za.co.neroland.nerolandcore.demo.DemoLayout;
import za.co.neroland.nerolandcore.demo.DemoPickerScreen;
import za.co.neroland.nerolandcore.demo.DemoRegistry;

/**
 * DEV ONLY: opens the game, goes through Singleplayer, <b>Nero Mods Demo</b> and the picker with every exhibit ticked,
 * and screenshots the picker, this mod's plot and each stop listed in {@code demo_shots.json}. Run it with
 * {@code ./gradlew :fabric:26.4.1:captureDemo}; it does nothing unless that task sets {@code neroland.demo.capture},
 * and its source set is never part of the release jar.
 *
 * <p>Cameras, targets and blocks to open are relative to the plot's north-west floor corner, so a shot list survives
 * other exhibits being added before this one. The HUD, hand and chat are hidden, and nothing about the player is
 * logged.
 */
@SuppressWarnings("UnstableApiUsage")
public final class DemoWorldClientGameTest implements FabricClientGameTest {

    private static final String LOG = "[demo-capture] ";
    private static final int KEY_ENTER = 257;
    /** {@code {x+3}}, {@code {y+1}}, {@code {z+7}} in a shot command: an absolute plot coordinate. */
    private static final Pattern PLACE = Pattern.compile("\\{([xyz])\\+(\\d+)}");

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!Boolean.getBoolean("neroland.demo.capture")) {
            return; // another client game test run of this source set
        }
        JsonObject spec = readSpec();
        String modId = spec.get("modId").getAsString();
        Path out = outputDir();
        DemoLayout.Plot plot = plot(modId);
        Vec3 origin = new Vec3(plot.minX(), DemoLayout.FLOOR_Y, plot.minZ());
        context.getInput().resizeWindow(1920, 1080);
        context.runOnClient(mc -> mc.options.bobView().set(false));

        context.setScreen(() -> new SelectWorldScreen(new TitleScreen()));
        context.waitFor(mc -> button(mc.gui.screen(), DemoClient.BUTTON_KEY) != null, 400);
        context.runOnClient(mc -> press(mc.gui.screen(), DemoClient.BUTTON_KEY));
        context.waitForScreen(DemoPickerScreen.class);
        context.waitTicks(10);
        shot(context, out, "00_picker");

        context.runOnClient(mc -> press(mc.gui.screen(), "demo.nerolandcore.picker.create"));
        context.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.screen() == null, 20 * 300);
        context.runOnClient(mc -> {
            mc.options.renderDistance().set(8);
            if (!mc.gui.hud.isHidden()) {
                mc.gui.hud.toggle(); // hides the HUD, hand and chat
            }
        });
        context.waitTicks(100);

        capture(context, spec, origin, out, false);

        // Save, leave and open the same world again: an exhibit must still be there and running.
        String level = context.computeOnClient(mc -> mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT)
                .toAbsolutePath().normalize().getFileName().toString());
        leave(context);
        context.runOnClient(mc -> mc.createWorldOpenFlows().openWorld(level, () -> mc.setScreenAndShow(new TitleScreen())));
        context.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.screen() == null, 20 * 300);
        context.waitTicks(100);
        capture(context, spec, origin, out.resolve("reopened"), true);
        leave(context);
        context.setScreen(TitleScreen::new);
        context.waitTicks(5);
        System.out.println(LOG + "finished");
    }

    /** Takes the shots of {@code spec}; after reopening the world, only the ones that open no screen. */
    private static void capture(ClientGameTestContext context, JsonObject spec, Vec3 origin, Path out,
            boolean reopened) {
        int index = 1;
        for (JsonElement element : spec.getAsJsonArray("shots")) {
            JsonObject s = element.getAsJsonObject();
            if (reopened && s.has("open")) {
                index++;
                continue;
            }
            String name = String.format("%02d_%s", index++, s.get("slug").getAsString());
            Vec3 camera = origin.add(vec(s.getAsJsonArray("camera")));
            Vec3 target = origin.add(vec(s.getAsJsonArray("target")));
            hold(context, camera, target, 20);
            if (s.has("commands")) {
                for (JsonElement command : s.getAsJsonArray("commands")) {
                    String text = absolute(command.getAsString(), origin);
                    context.runOnClient(mc -> mc.player.connection.sendCommand(text));
                    hold(context, camera, target, 2);
                }
            }
            hold(context, camera, target, s.has("settleTicks") ? s.get("settleTicks").getAsInt() : 60);
            if (s.has("open")) {
                BlockPos pos = BlockPos.containing(origin.add(vec(s.getAsJsonArray("open"))));
                context.runOnClient(mc -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
                for (int i = 0; i < 40 && !context.computeOnClient(mc -> mc.gui.screen() != null); i++) {
                    context.waitTick();
                }
                context.waitTicks(20);
                if (!context.computeOnClient(mc -> mc.gui.screen() != null)) {
                    System.out.println(LOG + "no screen opened for " + name);
                }
            }
            shot(context, out, name);
            if (context.computeOnClient(mc -> mc.gui.screen() != null)) {
                context.runOnClient(mc -> {
                    mc.player.closeContainer();
                    if (mc.gui.screen() != null) {
                        mc.setScreenAndShow(null);
                    }
                });
                context.waitTicks(5);
            }
        }
    }

    private static void leave(ClientGameTestContext context) {
        context.runOnClient(mc -> mc.disconnectFromWorld(Component.literal("Demo capture finished")));
        context.waitForScreen(TitleScreen.class);
        context.waitFor(mc -> mc.getSingleplayerServer() == null && mc.level == null, 20 * 60);
        context.waitTicks(40);
    }

    private static DemoLayout.Plot plot(String modId) {
        List<DemoLayout.Plot> plots = DemoRegistry.layout(DemoRegistry.available());
        for (DemoLayout.Plot plot : plots) {
            if (plot.moduleId().equals(modId)) {
                return plot;
            }
        }
        throw new AssertionError("no demo exhibit is registered for " + modId);
    }

    private static String absolute(String command, Vec3 origin) {
        Matcher m = PLACE.matcher(command);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            double base = switch (m.group(1)) {
                case "x" -> origin.x;
                case "y" -> origin.y;
                default -> origin.z;
            };
            m.appendReplacement(out, Integer.toString((int) base + Integer.parseInt(m.group(2))));
        }
        return m.appendTail(out).toString();
    }

    /** Keeps the player still at {@code at}, looking at {@code target}, for {@code ticks} ticks. */
    private static void hold(ClientGameTestContext context, Vec3 at, Vec3 target, int ticks) {
        Vec3 d = target.subtract(at);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        for (int i = 0; i < ticks; i++) {
            context.runOnClient(mc -> pin(mc, at, yaw, pitch));
            context.waitTick();
        }
    }

    private static void pin(Minecraft mc, Vec3 at, float yaw, float pitch) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        player.getAbilities().flying = true;
        player.snapTo(at.x, at.y, at.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static Button button(Screen screen, String key) {
        if (screen == null) {
            return null;
        }
        for (GuiEventListener child : screen.children()) {
            if (child instanceof Button b && b.getMessage().getContents() instanceof TranslatableContents t
                    && key.equals(t.getKey())) {
                return b;
            }
        }
        return null;
    }

    private static void press(Screen screen, String key) {
        Button b = button(screen, key);
        if (b == null) {
            throw new AssertionError("button " + key + " not found on " + screen);
        }
        b.onPress(new KeyEvent(KEY_ENTER, 0, 0, false));
    }

    private static void shot(ClientGameTestContext context, Path out, String name) {
        Path written = context.takeScreenshot(TestScreenshotOptions.of(name)
                .disableCounterPrefix()
                .withSize(1920, 1080)
                .withDestinationDir(out));
        System.out.println(LOG + "wrote " + written.getFileName());
    }

    private static JsonObject readSpec() {
        try (InputStream in = DemoWorldClientGameTest.class.getResourceAsStream("/demo_shots.json")) {
            if (in == null) {
                throw new AssertionError("demo_shots.json is missing from the gametest resources");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        } catch (IOException e) {
            throw new AssertionError("demo_shots.json could not be read", e);
        }
    }

    private static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static Path outputDir() {
        String prop = System.getProperty("neroland.demo.outDir");
        if (prop != null && !prop.isBlank()) {
            return Path.of(prop);
        }
        return FabricLoader.getInstance().getGameDir().resolve("screenshots").resolve("demo");
    }
}
