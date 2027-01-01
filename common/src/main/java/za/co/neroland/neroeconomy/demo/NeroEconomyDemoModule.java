package za.co.neroland.neroeconomy.demo;

//? if >=26.3 {
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import za.co.neroland.nerolandcore.demo.DemoBuildContext;
import za.co.neroland.nerolandcore.demo.DemoFootprint;
import za.co.neroland.nerolandcore.demo.DemoModule;
import za.co.neroland.nerolandcore.demo.DemoRegistry;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.block.MerchantStallBlockEntity;
import za.co.neroland.neroeconomy.command.GalleryBuilder;
import za.co.neroland.neroeconomy.registry.ModBlocks;
import za.co.neroland.neroeconomy.registry.ModItems;
import za.co.neroland.neroeconomy.simulation.Simulation;

// NeroEconomy's exhibit in a Neroland Core Nero Mods Demo world: four stops facing the path through the middle of the
// plot. North: three stocked Player Shops and three Merchant House stalls. South: a bank and a trading hall.
// The Player Shops are demo shops under the made-up all-zero account: they hold no escrow and cannot be bought from.
// The stalls sell for real. Fixed offsets only, and nothing about the player is read or stored.
public final class NeroEconomyDemoModule implements DemoModule {

    private static final DemoFootprint FOOTPRINT = DemoFootprint.of(30, 20);
    private static final UUID DEMO_OWNER = new UUID(0L, 0L);

    // The north stops face south across the path, the south stops face north.
    private static final int NORTH_FRONT = 7;
    private static final int SOUTH_FRONT = 13;

    // Enough simulation steps for the Merchant Houses to have a little of everything they sell in stock.
    private static final int OPENING_STEPS = 3;

    public static void register() {
        try {
            DemoRegistry.register(new NeroEconomyDemoModule());
        } catch (RuntimeException | LinkageError e) {
            NeroEconomyCommon.LOGGER.warn("[NeroEconomy] demo module not registered: {}", e.getClass().getSimpleName());
        }
    }

    @Override
    public String modId() {
        return NeroEconomyCommon.MOD_ID;
    }

    @Override
    public Component displayName() {
        return Component.translatable("demo.neroeconomy.name");
    }

    @Override
    public Identifier icon() {
        return Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "textures/item/credit_chip.png");
    }

    @Override
    public DemoFootprint footprint() {
        return FOOTPRINT;
    }

    @Override
    public List<Component> guide() {
        return List.of(Component.translatable("demo.neroeconomy.guide.1"),
                Component.translatable("demo.neroeconomy.guide.2"),
                Component.translatable("demo.neroeconomy.guide.3"));
    }

    @Override
    public void build(DemoBuildContext ctx) {
        // Core may build before this mod's own server-started listener has run; binding twice is harmless.
        if (NeroEconomyCommon.CURRENCY_PROVIDER.serverOrNull() != ctx.server()) {
            NeroEconomyCommon.CURRENCY_PROVIDER.bind(ctx.server());
        }
        shops(ctx);
        houses(ctx);
        bank(ctx);
        registry(ctx);
        hall(ctx);
        // The Houses open their stalls now instead of at the first simulation step, minutes later.
        Simulation.stepNow(ctx.server(), OPENING_STEPS);
    }

    private static void shops(DemoBuildContext ctx) {
        fill(ctx, 2, 0, 4, 14, 0, NORTH_FRONT + 1, Blocks.POLISHED_DEEPSLATE);
        shop(ctx, 3, "light_blue_wool", Blocks.DIAMOND_BLOCK, new ItemStack(Items.DIAMOND, 12), 180L);
        shop(ctx, 7, "yellow_wool", Blocks.GOLD_BLOCK, new ItemStack(Items.GOLD_INGOT, 32), 24L);
        shop(ctx, 11, "red_wool", Blocks.IRON_BLOCK, new ItemStack(Items.IRON_INGOT, 48), 6L);
        sign(ctx, "shops", 8, 6, NORTH_FRONT);
    }

    private static void shop(DemoBuildContext ctx, int x, String awning, Block goods, ItemStack stock, long price) {
        booth(ctx, x, awning, Blocks.SPRUCE_PLANKS, goods, stock.getItem());
        BlockPos pos = ctx.at(x + 1, 1, NORTH_FRONT);
        ctx.set(pos, facing(ModBlocks.PLAYER_SHOP.get(), Direction.SOUTH));
        GalleryBuilder.stockDemoShop(ctx.level(), pos, DEMO_OWNER, stock, price);
    }

    private static void houses(DemoBuildContext ctx) {
        fill(ctx, 15, 0, 4, 27, 0, NORTH_FRONT + 1, Blocks.STONE_BRICKS);
        stall(ctx, 16, "growers", "lime_wool", Blocks.HAY_BLOCK, Items.BREAD);
        stall(ctx, 20, "masons", "orange_wool", Blocks.BRICKS, Items.STONE);
        stall(ctx, 24, "smiths", "gray_wool", Blocks.COAL_BLOCK, Items.COAL);
        sign(ctx, "houses", 21, 6, NORTH_FRONT);
    }

    private static void stall(DemoBuildContext ctx, int x, String house, String awning, Block goods, Item shown) {
        booth(ctx, x, awning, Blocks.STONE_BRICKS, goods, shown);
        BlockPos pos = ctx.at(x + 1, 1, NORTH_FRONT);
        ctx.set(pos, facing(ModBlocks.MERCHANT_STALL.get(), Direction.SOUTH));
        if (ctx.level().getBlockEntity(pos) instanceof MerchantStallBlockEntity stall) {
            stall.cycleHouse(List.of(house));
        }
    }

    // A market booth three wide and three deep on the north side: counter ends, a striped awning, goods on both
    // sides and the item for sale framed on the back wall. The middle of the counter is left for the shop block.
    private static void booth(DemoBuildContext ctx, int x, String awning, Block wall, Block goods, Item shown) {
        int back = NORTH_FRONT - 2;
        fill(ctx, x, 1, back, x + 2, 3, back, wall);
        for (int side = x; side <= x + 2; side += 2) {
            fill(ctx, side, 1, NORTH_FRONT, side, 1, NORTH_FRONT, wall);
            fill(ctx, side, 2, NORTH_FRONT, side, 3, NORTH_FRONT, Blocks.SPRUCE_FENCE);
            fill(ctx, side, 1, back + 1, side, side == x ? 2 : 1, back + 1, goods);
        }
        fill(ctx, x, 4, back, x + 2, 4, NORTH_FRONT + 1, vanilla(awning));
        fill(ctx, x + 1, 4, back, x + 1, 4, NORTH_FRONT + 1, vanilla("white_wool"));
        frame(ctx, x + 1, 2, back + 1, Direction.SOUTH, shown);
    }

    private static void bank(DemoBuildContext ctx) {
        int back = SOUTH_FRONT + 4;
        fill(ctx, 3, 0, SOUTH_FRONT - 1, 13, 0, back, Blocks.SMOOTH_QUARTZ);
        fill(ctx, 4, 1, back, 12, 4, back, Blocks.QUARTZ_BRICKS);
        fill(ctx, 4, 1, SOUTH_FRONT + 1, 4, 4, back, Blocks.QUARTZ_BRICKS);
        fill(ctx, 12, 1, SOUTH_FRONT + 1, 12, 4, back, Blocks.QUARTZ_BRICKS);
        for (int x : new int[] {4, 6, 10, 12}) {
            fill(ctx, x, 1, SOUTH_FRONT, x, 4, SOUTH_FRONT, Blocks.QUARTZ_PILLAR);
        }
        fill(ctx, 3, 5, SOUTH_FRONT - 1, 13, 5, back, Blocks.SMOOTH_QUARTZ);
        // The vault: gold behind bars, under a skylight.
        fill(ctx, 5, 5, back - 2, 11, 5, back - 1, Blocks.GLASS);
        fill(ctx, 5, 1, back - 1, 11, 1, back - 1, Blocks.GOLD_BLOCK);
        fill(ctx, 6, 2, back - 1, 10, 2, back - 1, Blocks.GOLD_BLOCK);
        fill(ctx, 7, 3, back - 1, 9, 3, back - 1, Blocks.GOLD_BLOCK);
        fill(ctx, 5, 1, back - 2, 11, 4, back - 2, Blocks.IRON_BARS);
        for (int x = 6; x <= 10; x += 2) {
            fill(ctx, x, 5, SOUTH_FRONT + 1, x, 5, SOUTH_FRONT + 1, Blocks.SEA_LANTERN);
        }
        ctx.set(ctx.at(8, 1, SOUTH_FRONT + 1), facing(ModBlocks.BANK_TERMINAL.get(), Direction.NORTH));
        frame(ctx, 6, 2, SOUTH_FRONT - 1, Direction.NORTH, ModItems.CREDIT_CHIP.get());
        frame(ctx, 10, 2, SOUTH_FRONT - 1, Direction.NORTH, ModItems.TRADERS_HANDBOOK.get());
        sign(ctx, "bank", 8, 7, SOUTH_FRONT);
    }

    // The Company Registry stands in the gap between the bank and the hall. No company is founded here.
    private static void registry(DemoBuildContext ctx) {
        fill(ctx, 14, 0, SOUTH_FRONT - 1, 15, 0, SOUTH_FRONT + 1, Blocks.SMOOTH_QUARTZ);
        ctx.set(ctx.at(14, 1, SOUTH_FRONT), facing(ModBlocks.COMPANY_REGISTRY.get(), Direction.NORTH));
        ctx.guide(ctx.at(14, 4, SOUTH_FRONT - 1), List.of(Component.translatable("demo.neroeconomy.registry.title"),
                Component.translatable("demo.neroeconomy.registry.try"),
                Component.translatable("demo.neroeconomy.registry.shares")));
    }

    private static void hall(DemoBuildContext ctx) {
        int back = SOUTH_FRONT + 3;
        fill(ctx, 16, 0, SOUTH_FRONT - 1, 26, 0, back, Blocks.POLISHED_DEEPSLATE);
        fill(ctx, 16, 1, back, 26, 4, back, Blocks.DEEPSLATE_TILES);
        fill(ctx, 16, 5, back - 1, 26, 5, back, Blocks.POLISHED_DEEPSLATE);
        for (int x = 16; x <= 26; x += 10) {
            fill(ctx, x, 1, back - 1, x, 4, back - 1, Blocks.POLISHED_DEEPSLATE);
        }
        for (int x = 18; x <= 24; x += 2) {
            fill(ctx, x, 4, back, x, 4, back, Blocks.SEA_LANTERN);
        }
        // A counter brings the screens to eye level.
        fill(ctx, 17, 1, back - 1, 25, 1, back - 1, Blocks.QUARTZ_BRICKS);
        Block[] terminals = {ModBlocks.MARKET_BOARD.get(), ModBlocks.EXCHANGE_TERMINAL.get(),
            ModBlocks.EXCHANGE_TERMINAL.get(), ModBlocks.TRADING_TERMINAL.get()};
        for (int i = 0; i < terminals.length; i++) {
            ctx.set(ctx.at(18 + 2 * i, 2, back - 1), facing(terminals[i], Direction.NORTH));
        }
        sign(ctx, "hall", 21, 7, back - 1);
    }

    private static void sign(DemoBuildContext ctx, String stop, int x, int y, int z) {
        ctx.guide(ctx.at(x, y, z), List.of(Component.translatable("demo.neroeconomy." + stop + ".title"),
                Component.translatable("demo.neroeconomy." + stop + ".try")));
    }

    private static void frame(DemoBuildContext ctx, int x, int y, int z, Direction front, Item item) {
        ItemFrame frame = new ItemFrame(ctx.level(), ctx.at(x, y, z), front);
        frame.setItem(new ItemStack(item), false);
        ctx.level().addFreshEntity(frame);
    }

    private static BlockState facing(Block block, Direction front) {
        return block.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static Block vanilla(String path) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(path));
    }

    private static void fill(DemoBuildContext ctx, int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(ctx.at(x0, y0, z0), ctx.at(x1, y1, z1))) {
            ctx.set(pos.immutable(), block.defaultBlockState());
        }
    }
}
//?}
