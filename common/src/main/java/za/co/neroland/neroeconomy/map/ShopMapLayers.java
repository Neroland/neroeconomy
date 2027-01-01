package za.co.neroland.neroeconomy.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.market.ListingSource;
import za.co.neroland.neroeconomy.market.MarketListing;
import za.co.neroland.neroeconomy.market.MarketSavedData;
import za.co.neroland.neroeconomy.shop.ShopOwnershipState;
import za.co.neroland.nerolandcore.map.MapBounds;
import za.co.neroland.nerolandcore.map.MapCard;
import za.co.neroland.nerolandcore.map.MapLabel;
import za.co.neroland.nerolandcore.map.MapLayerInfo;
import za.co.neroland.nerolandcore.map.MapLayerProvider;
import za.co.neroland.nerolandcore.map.MapLayerRegistry;
import za.co.neroland.nerolandcore.map.MapLayerSink;
import za.co.neroland.nerolandcore.map.MapMarker;
import za.co.neroland.nerolandcore.map.MapScope;
import za.co.neroland.nerolandcore.map.MapViewer;

/**
 * NeroEconomy's map layers, offered through Neroland Core's map registry; NeroEconomy depends on no map mod.
 *
 * <p>{@code my_shops} is an {@link MapScope#OWNER} layer: the shop blocks the viewer's own UUID owns in
 * {@link ShopOwnershipState}, those of a company they run as manager or owner, and nothing else. A company's shop looks
 * like any other and has no card.
 *
 * <p>{@code listed_shops} is a {@link MapScope#PUBLIC} layer: only the shops whose owner chose, from the hub's Shop
 * tab, to list them on maps (off by default). It returns each shop's position and a fixed lang-key label, never the
 * owner's name, UUID or online state, and it is the same for every viewer. An unlisted shop is never shown to anyone
 * but its owner, by proximity or otherwise.
 *
 * <p><b>Marker cards</b> (Core 1.27.0). A {@code my_shops} marker whose shop has a live, non-demo Player Shop listing
 * of the viewer's own carries a {@link MapCard} naming the link module's {@code orders} section narrowed to that
 * listing ({@link #CARD_PARAM_LISTING}): the listing id is the one the section already sends the owner in its
 * {@code shops} rows, never a position or a person. The consumer asks the section as the viewer, so a card shows only
 * what the owner's own {@code orders} section shows. No actions: every shop-related action moves value and needs a
 * request id. A {@code listed_shops} marker (someone else's shop, possibly) and a demo or empty shop carry no card.
 */
public final class ShopMapLayers implements MapLayerProvider {

    private static final Logger LOG = LoggerFactory.getLogger("NeroEconomy/Map");

    public static final Identifier MY_SHOPS = Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "my_shops");
    public static final Identifier LISTED_SHOPS =
            Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "listed_shops");
    static final Identifier ICON = Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "my_shop");
    static final Identifier LISTED_ICON = Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "listed_shop");

    /** The link module and section a {@code my_shops} card shows. */
    static final String CARD_MODULE = "neroeconomy";
    static final String CARD_SECTION = "orders";
    /** The {@code orders} parameter that narrows its {@code shops} rows to one listing id. */
    static final String CARD_PARAM_LISTING = "listing";

    private static final List<MapLayerInfo> LAYERS = List.of(
            MapLayerInfo.of(MY_SHOPS, "map.layer.neroeconomy.my_shops", ICON, MapScope.OWNER),
            MapLayerInfo.of(LISTED_SHOPS, "map.layer.neroeconomy.listed_shops", LISTED_ICON, MapScope.PUBLIC));

    /** The one read {@code my_shops} needs: the shop location keys an owner UUID holds ({@code locationsOf}). */
    @FunctionalInterface
    interface ShopIndex {
        List<String> locationsOf(UUID owner);
    }

    /** The one read {@code listed_shops} needs: the location keys of every listed shop, with no owner. */
    @FunctionalInterface
    interface ListedIndex {
        List<String> listedLocations();
    }

    /**
     * The one read a card needs: for an owner, the location key of each of their own live, non-demo Player Shop
     * listings mapped to that listing's id ({@code orders} already sends the owner these ids).
     */
    @FunctionalInterface
    interface ListingIndex {
        Map<String, String> shopListingsOf(UUID owner);
    }

    private final Function<MinecraftServer, ShopIndex> stores;
    private final Function<MinecraftServer, ListedIndex> listed;
    private final Function<MinecraftServer, ListingIndex> listings;

    ShopMapLayers(Function<MinecraftServer, ShopIndex> stores) {
        this(stores, server -> List::of);
    }

    ShopMapLayers(Function<MinecraftServer, ShopIndex> stores, Function<MinecraftServer, ListedIndex> listed) {
        this(stores, listed, server -> owner -> Map.of());
    }

    ShopMapLayers(Function<MinecraftServer, ShopIndex> stores, Function<MinecraftServer, ListedIndex> listed,
            Function<MinecraftServer, ListingIndex> listings) {
        this.stores = stores;
        this.listed = listed;
        this.listings = listings;
    }

    /** Registers the provider with Core's map registry. Never throws. */
    public static void register() {
        try {
            MapLayerRegistry.register(new ShopMapLayers(
                    server -> server == null ? null : owner -> withCompanies(ShopOwnershipState.get(server)::locationsOf,
                            owner, CompanyWork.enabled() ? EconomyStore.get(server).companies().worksFor(owner) : List.of()),
                    server -> server == null ? null : ShopOwnershipState.get(server)::listedLocations,
                    server -> server == null ? null
                            : owner -> shopListings(MarketSavedData.get(server).listingsOf(owner), owner)));
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("NeroEconomy map layer not registered ({})", e.getClass().getSimpleName());
        }
    }

    /** The viewer's own shops, then those of every company in which they may change shops. */
    static List<String> withCompanies(ShopIndex shops, UUID viewer, List<Company> companies) {
        List<String> out = new ArrayList<>(shops.locationsOf(viewer));
        for (Company one : companies) {
            if (one.may(viewer, CompanyPermission.SHOP)) {
                out.addAll(shops.locationsOf(one.id()));
            }
        }
        return out;
    }

    @Override
    public String modId() {
        return NeroEconomyCommon.MOD_ID;
    }

    @Override
    public List<MapLayerInfo> layers() {
        return LAYERS;
    }

    @Override
    public void query(MapViewer viewer, ResourceKey<Level> dimension, MapBounds bounds, MapLayerSink sink) {
        if (viewer == null || dimension == null || bounds == null || sink == null) {
            return;
        }
        listedShops(viewer, dimension, bounds, sink);
        ShopIndex store = stores.apply(viewer.server());
        if (store == null) {
            return;
        }
        List<BlockPos> shops = shopsOf(store, viewer.id(), dimension);
        BlockPos from = viewer.position().orElse(new BlockPos(bounds.centreX(), 64, bounds.centreZ()));
        shops.sort(Comparator.comparingDouble(p -> p.distSqr(from)));
        Map<String, String> own = shops.isEmpty() ? Map.of() : ownListings(viewer);
        String prefix = dimension.identifier() + "|";
        for (BlockPos pos : shops) {
            if (sink.isFull(MY_SHOPS)) {
                return;
            }
            sink.marker(MapMarker.builder("shop/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ(), MY_SHOPS,
                    dimension, pos).label(MapLabel.translatable("map.neroeconomy.my_shop"))
                    .card(shopCard(own.get(prefix + pos.asLong()))).build());
        }
    }

    /** The viewer's own shop listings by location key; empty when the market cannot be read. */
    private Map<String, String> ownListings(MapViewer viewer) {
        ListingIndex index = listings.apply(viewer.server());
        if (index == null) {
            return Map.of();
        }
        Map<String, String> own = index.shopListingsOf(viewer.id());
        return own == null ? Map.of() : own;
    }

    /**
     * The card on one of the viewer's own shop markers: {@code orders} narrowed to {@code listingId}, or {@code null}
     * (no card) when the shop has no listing or the id is not a listing id. No actions.
     */
    static MapCard shopCard(String listingId) {
        String id = listingId(listingId);
        return id == null ? null : MapCard.of(CARD_MODULE, CARD_SECTION).withParam(CARD_PARAM_LISTING, id);
    }

    /** {@code value} as a canonical listing id (a lower-case UUID string), or {@code null} when it is not one. */
    static String listingId(String value) {
        if (value == null || value.isBlank() || value.length() > 36) {
            return null;
        }
        try {
            UUID id = UUID.fromString(value.strip());
            String canonical = id.toString();
            return canonical.equalsIgnoreCase(value.strip()) ? canonical : null;
        } catch (IllegalArgumentException notAnId) {
            return null;
        }
    }

    /**
     * Location key to listing id for {@code owner}'s own live Player Shop listings: never a demo row, never a
     * market-board listing or sell order, never another seller's row. The first listing at a location wins.
     */
    static Map<String, String> shopListings(List<? extends MarketListing> rows, UUID owner) {
        Map<String, String> out = new LinkedHashMap<>();
        if (rows == null || owner == null) {
            return out;
        }
        for (MarketListing row : rows) {
            if (row == null || row.demo() || row.source() != ListingSource.PLAYER_SHOP || !owner.equals(row.seller())
                    || row.location() == null || row.location().isEmpty()) {
                continue;
            }
            out.putIfAbsent(row.location(), row.listingId().toString());
        }
        return out;
    }

    /**
     * The listed shops inside {@code bounds}, nearest the bounds' centre first: the same answer for every viewer,
     * online or not, since the owner consented to the listing itself and the viewer's identity plays no part.
     */
    private void listedShops(MapViewer viewer, ResourceKey<Level> dimension, MapBounds bounds, MapLayerSink sink) {
        ListedIndex index = listed.apply(viewer.server());
        if (index == null) {
            return;
        }
        List<BlockPos> shops = new ArrayList<>();
        for (BlockPos pos : decode(index.listedLocations(), dimension)) {
            if (bounds.contains(pos.getX(), pos.getZ())) {
                shops.add(pos);
            }
        }
        BlockPos centre = new BlockPos(bounds.centreX(), 64, bounds.centreZ());
        shops.sort(Comparator.<BlockPos>comparingDouble(p -> p.distSqr(centre)).thenComparingLong(BlockPos::asLong));
        for (BlockPos pos : shops) {
            if (sink.isFull(LISTED_SHOPS)) {
                return;
            }
            sink.marker(MapMarker.builder("listed_shop/" + pos.getX() + "_" + pos.getY() + "_" + pos.getZ(),
                    LISTED_SHOPS, dimension, pos).label(MapLabel.translatable("map.neroeconomy.listed_shop")).build());
        }
    }

    /** The viewer's own shop positions in {@code dimension}, decoded from the store's location keys. */
    static List<BlockPos> shopsOf(ShopIndex store, UUID viewer, ResourceKey<Level> dimension) {
        if (store == null || viewer == null || dimension == null) {
            return new ArrayList<>();
        }
        return decode(store.locationsOf(viewer), dimension);
    }

    /** The positions in {@code dimension} among stored {@code dimension|packedPosition} keys; bad keys are skipped. */
    static List<BlockPos> decode(List<String> locations, ResourceKey<Level> dimension) {
        List<BlockPos> out = new ArrayList<>();
        if (locations == null || dimension == null) {
            return out;
        }
        String prefix = dimension.identifier() + "|";
        for (String location : locations) {
            if (!location.startsWith(prefix)) {
                continue;
            }
            try {
                out.add(BlockPos.of(Long.parseLong(location.substring(prefix.length()))));
            } catch (NumberFormatException malformed) {
                // A key this build did not write: skip it rather than guess.
            }
        }
        return out;
    }
}
