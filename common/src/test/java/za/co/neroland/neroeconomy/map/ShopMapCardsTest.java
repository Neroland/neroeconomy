package za.co.neroland.neroeconomy.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import za.co.neroland.neroeconomy.market.ListingSource;
import za.co.neroland.neroeconomy.market.MarketListing;
import za.co.neroland.nerolandcore.map.MapBounds;
import za.co.neroland.nerolandcore.map.MapCard;
import za.co.neroland.nerolandcore.map.MapLayerConformance;
import za.co.neroland.nerolandcore.map.MapLayerRegistry;
import za.co.neroland.nerolandcore.map.MapMarker;
import za.co.neroland.nerolandcore.map.MapQueryResult;
import za.co.neroland.nerolandcore.map.MapViewer;

/**
 * Marker cards on {@code my_shops} (0.11.0): only the viewer's own shops with a live, non-demo listing carry a card;
 * the card names the {@code orders} section narrowed to the listing id the owner already receives, offers no action
 * and never carries a position or a person; {@code listed_shops} markers never carry one.
 */
class ShopMapCardsTest {

    static final UUID OWNER = ShopMapLayersTest.OWNER;
    static final UUID STRANGER = ShopMapLayersTest.STRANGER;
    static final UUID THIRD = ShopMapLayersTest.THIRD;
    static final UUID ERASED = ShopMapLayersTest.ERASED;
    static final String LISTING_A = "10000000-0000-4000-8000-00000000000a";
    static final String LISTING_THIRD = "10000000-0000-4000-8000-00000000000c";

    /** The owner's shop at (3,64,4) has a listing; their shop at (-40,70,12) is empty (or a demo, filtered). */
    static ShopMapLayers.ListingIndex listings() {
        return owner -> {
            Map<String, String> out = new HashMap<>();
            if (OWNER.equals(owner)) {
                out.put(ShopMapLayersTest.key(ShopMapLayersTest.HOME, new BlockPos(3, 64, 4)), LISTING_A);
            } else if (THIRD.equals(owner)) {
                out.put(ShopMapLayersTest.key(ShopMapLayersTest.HOME, new BlockPos(6, 64, 1)), LISTING_THIRD);
            }
            return out;
        };
    }

    static ShopMapLayers provider() {
        ShopMapLayers.ShopIndex index = ShopMapLayersTest.index(ShopMapLayersTest.rows(true));
        return new ShopMapLayers(server -> index, server -> ShopMapLayersTest::listed, server -> listings());
    }

    @Test
    void conformanceWithCards() {
        MapLayerConformance.create(provider())
                .viewers(ShopMapLayersTest.at(OWNER, 0, 0), ShopMapLayersTest.at(STRANGER, 5, 0))
                .dimensions(ShopMapLayersTest.HOME, ShopMapLayersTest.MOON)
                .bounds(MapBounds.around(0, 0, 512))
                .farBounds(MapBounds.around(20_000, 20_000, 256))
                .forbiddenText("Trudy", "Sam", LISTING_THIRD)
                .forbiddenIds(OWNER, THIRD, ERASED, STRANGER)
                .expectEntitledSees(ShopMapLayers.MY_SHOPS, 2)
                .expectEntitledSees(ShopMapLayers.LISTED_SHOPS, 2)
                .verify();
    }

    private static List<MapMarker> markers(UUID viewer) {
        MapLayerRegistry.register(provider());
        MapQueryResult r = MapLayerRegistry.query("neroeconomy", MapViewer.forTest(viewer, null, null, null),
                ShopMapLayersTest.HOME, MapBounds.around(0, 0, 1024));
        assertFalse(r.failed());
        return new ArrayList<>(r.markers());
    }

    @Test
    void onlyOwnShopsWithAListingCarryACard() {
        int cards = 0;
        for (MapMarker m : markers(OWNER)) {
            if (m.layer().equals(ShopMapLayers.LISTED_SHOPS)) {
                assertNull(m.card(), "a listed shop never carries a card");
            } else if (m.id().equals("shop/3_64_4")) {
                assertEquals(ShopMapLayers.shopCard(LISTING_A), m.card());
                cards++;
            } else {
                assertNull(m.card(), "a shop with no live listing (empty or demo) carries no card");
            }
        }
        assertEquals(1, cards);
        for (UUID viewer : List.of(STRANGER, THIRD, ERASED)) {
            for (MapMarker m : markers(viewer)) {
                if (m.layer().equals(ShopMapLayers.LISTED_SHOPS)) {
                    assertNull(m.card(), "viewer " + viewer + " gets no card on a listed shop");
                } else {
                    MapCard card = m.card();
                    assertTrue(card == null || !card.params().containsValue(LISTING_A),
                            "nobody but the owner is handed the owner's listing id");
                }
            }
        }
    }

    @Test
    void cardNamesTheOrdersSectionByListingIdWithNoActions() {
        MapCard card = ShopMapLayers.shopCard(LISTING_A);
        assertEquals("neroeconomy", card.moduleId());
        assertEquals("orders", card.section());
        assertEquals(Map.of("listing", LISTING_A), card.params());
        assertTrue(card.actions().isEmpty(), "every shop action moves value and needs a request id");
        assertEquals(card, ShopMapLayers.shopCard(LISTING_A.toUpperCase(java.util.Locale.ROOT)),
                "a listing id is canonicalised");
        assertNull(ShopMapLayers.shopCard(null));
        assertNull(ShopMapLayers.shopCard(""));
        assertNull(ShopMapLayers.shopCard("minecraft:overworld|123"), "a position is never an address");
        assertNull(ShopMapLayers.shopCard("not-a-uuid"));
    }

    @Test
    void shopListingsKeepOnlyTheOwnersLivePlayerShopRows() {
        UUID own = UUID.fromString(LISTING_A);
        List<MarketListing> rows;
        try {
            ItemStack stock = new ItemStack(Items.DIAMOND, 3);
            rows = List.of(
                    new MarketListing(own, OWNER, ListingSource.PLAYER_SHOP, stock, 10L, Long.MAX_VALUE, "home|1",
                            false, 0L),
                    new MarketListing(UUID.randomUUID(), OWNER, ListingSource.PLAYER_SHOP, stock, 10L,
                            Long.MAX_VALUE, "home|2", true, 0L),
                    new MarketListing(UUID.randomUUID(), THIRD, ListingSource.PLAYER_SHOP, stock, 10L,
                            Long.MAX_VALUE, "home|3", false, 0L),
                    new MarketListing(UUID.randomUUID(), OWNER, ListingSource.MARKET_BOARD, stock, 10L,
                            Long.MAX_VALUE, "", false, 0L),
                    new MarketListing(UUID.randomUUID(), OWNER, ListingSource.PLAYER_SHOP, stock, 10L,
                            Long.MAX_VALUE, "home|1", false, 0L));
        } catch (Throwable notBootstrapped) {
            Assumptions.abort("ItemStack needs a bootstrapped game on this Minecraft line");
            return;
        }
        assertEquals(Map.of("home|1", LISTING_A), ShopMapLayers.shopListings(rows, OWNER),
                "no demo row, no board row, no other seller's row; the first listing at a location wins");
        assertEquals(Map.of("home|3", rows.get(2).listingId().toString()), ShopMapLayers.shopListings(rows, THIRD));
        assertTrue(ShopMapLayers.shopListings(rows, STRANGER).isEmpty());
        assertTrue(ShopMapLayers.shopListings(null, OWNER).isEmpty());
        assertTrue(ShopMapLayers.shopListings(rows, null).isEmpty());
    }
}
