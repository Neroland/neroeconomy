package za.co.neroland.neroeconomy.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
//? if >=26.4 {
import net.minecraft.world.level.block.sounds.BlockSoundSets;
//?} else {
/*import net.minecraft.world.level.block.SoundType;
*///?}
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import za.co.neroland.nerolandcore.registry.RegistrationProvider;
import za.co.neroland.nerolandcore.registry.RegistrationProvider.RegistryEntry;
import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.block.AutoTraderBlock;
import za.co.neroland.neroeconomy.block.BankTerminalBlock;
import za.co.neroland.neroeconomy.block.CompanyRegistryBlock;
import za.co.neroland.neroeconomy.block.ExchangeTerminalBlock;
import za.co.neroland.neroeconomy.block.MerchantStallBlock;
import za.co.neroland.neroeconomy.block.PlayerShopBlock;
import za.co.neroland.neroeconomy.block.TradingTerminalBlock;
import za.co.neroland.neroeconomy.block.MarketBoardBlock;

public final class ModBlocks {
    public static final RegistrationProvider<Block> BLOCKS =
            RegistrationProvider.get(Registries.BLOCK, NeroEconomyCommon.MOD_ID);
    public static final RegistryEntry<BankTerminalBlock> BANK_TERMINAL = BLOCKS.register("bank_terminal",
            key -> new BankTerminalBlock(properties().setId(key)));
    public static final RegistryEntry<PlayerShopBlock> PLAYER_SHOP = BLOCKS.register("player_shop",
            key -> new PlayerShopBlock(properties().setId(key)));
    public static final RegistryEntry<TradingTerminalBlock> TRADING_TERMINAL = BLOCKS.register("trading_terminal",
            key -> new TradingTerminalBlock(properties().setId(key)));
    public static final RegistryEntry<MarketBoardBlock> MARKET_BOARD = BLOCKS.register("market_board",
            key -> new MarketBoardBlock(properties().setId(key)));
    public static final RegistryEntry<AutoTraderBlock> AUTO_TRADER = BLOCKS.register("auto_trader",
            key -> new AutoTraderBlock(properties().setId(key)));

    public static final RegistryEntry<ExchangeTerminalBlock> EXCHANGE_TERMINAL = BLOCKS.register("exchange_terminal",
            key -> new ExchangeTerminalBlock(properties().setId(key)));
    public static final RegistryEntry<MerchantStallBlock> MERCHANT_STALL = BLOCKS.register("merchant_stall",
            key -> new MerchantStallBlock(properties().setId(key)));
    public static final RegistryEntry<CompanyRegistryBlock> COMPANY_REGISTRY = BLOCKS.register("company_registry",
            key -> new CompanyRegistryBlock(properties().setId(key)));

    private ModBlocks() {
    }

    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F)
                //? if >=26.4 {
                .requiresCorrectToolForDrops().sound(BlockSoundSets.METAL).noOcclusion();
                //?} else {
                /*.requiresCorrectToolForDrops().sound(SoundType.METAL).noOcclusion();
                *///?}
    }

    public static void init() {
    }
}
