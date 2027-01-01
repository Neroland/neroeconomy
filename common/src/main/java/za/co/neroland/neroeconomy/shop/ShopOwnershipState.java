package za.co.neroland.neroeconomy.shop;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedDataType;

import za.co.neroland.nerolandcore.data.SavedDataCompat;
import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.economy.EconomySection;
import za.co.neroland.neroeconomy.economy.EconomyStore;

/**
 * Server-wide canonical shop ownership index, so erasure also reaches unloaded shops: the
 * shop-owner section of the economy store.
 *
 * <p>Each row may also carry the owner's consent to list that shop on other players' maps
 * ({@code listed_on_maps}, default off). Only the owner sets it; it is cleared when the row is
 * replaced or removed and when the owner is erased.
 */
public final class ShopOwnershipState extends EconomySection {
    /** The id this section was stored under when it was a store of its own; read once, on migration. */
    public static final Identifier ID = Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "shop_owners");
    public static final Codec<ShopOwnershipState> CODEC = codec();
    /** The pre-combined-store type. Only {@link EconomyStore} uses it, to migrate and then empty the old file. */
    public static final SavedDataType<ShopOwnershipState> TYPE =
            SavedDataCompat.type(ID, ShopOwnershipState::new, CODEC);

    private final Map<String, UUID> owners = new LinkedHashMap<>();
    /** Location keys whose owner chose to list the shop on maps. Always a subset of {@link #owners}. */
    private final Set<String> listed = new LinkedHashSet<>();

    public ShopOwnershipState() { }

    /** The shop-owner section of the world's economy store. */
    public static ShopOwnershipState get(MinecraftServer server) {
        return EconomyStore.get(server).shopOwners();
    }

    /**
     * Erasure entry point; tolerates an unknown player. The purge is pushed into Core's recovery
     * backup in the same request, because that backup is a second copy of the same rows.
     */
    public static void eraseFor(MinecraftServer server, UUID player) {
        if (server == null || player == null) return;
        get(server).forgetPlayer(player);
        EconomyStore.afterErasure(server, player);
    }

    @Override public boolean isEmpty() { return owners.isEmpty(); }

    public UUID owner(ServerLevel level, BlockPos pos) { return owners.get(key(level, pos)); }
    /** Who owns the shop stored under a {@code dimension|packedPosition} key: a player or a company; null for nobody. */
    public UUID owner(String location) { return location == null ? null : owners.get(location); }
    /**
     * Records who placed the shop at this position. A row already there is replaced: it can only
     * belong to an earlier shop whose removal was never reported, and the new shop is the placer's.
     */
    public void claim(ServerLevel level, BlockPos pos, UUID player) {
        claimKey(key(level, pos), player);
    }

    /** {@link #claim} for a location that is already a key. */
    public void claimKey(String location, UUID player) {
        if (player == null || location == null) return;
        // A replaced row is a different shop: its consent to be listed does not carry over.
        boolean unlisted = listed.remove(location);
        if (!player.equals(owners.put(location, player)) || unlisted) setDirty();
    }
    public void remove(ServerLevel level, BlockPos pos) { removeKey(key(level, pos)); }
    /** Drops the row stored under a {@code dimension|packedPosition} key. @return true when one existed */
    public boolean removeKey(String location) {
        if (owners.remove(location) == null) return false;
        listed.remove(location);
        setDirty();
        return true;
    }

    /**
     * The owner lists ({@code true}) or unlists ({@code false}) the shop stored under {@code location} on other
     * players' maps. Refused unless {@code player} owns that row.
     *
     * @return true when {@code player} owns the shop (whether or not the setting changed)
     */
    public boolean setListedOnMaps(String location, UUID player, boolean list) {
        if (location == null || player == null || !player.equals(owners.get(location))) return false;
        if (list ? listed.add(location) : listed.remove(location)) setDirty();
        return true;
    }

    /** Whether the shop stored under {@code location} is listed on maps. */
    public boolean listedOnMaps(String location) { return location != null && listed.contains(location); }

    /** The location keys of every shop its owner listed on maps; no owner is returned with them. */
    public List<String> listedLocations() { return List.copyOf(listed); }
    /** Every stored location key, for the stranded-shop sweep. */
    public List<String> locations() { return List.copyOf(owners.keySet()); }
    /** The location keys of every shop this player owns, for their own Shop tab; never anyone else's. */
    public List<String> locationsOf(UUID player) {
        List<String> out = new ArrayList<>();
        if (player != null) owners.forEach((location, owner) -> {
            if (player.equals(owner)) out.add(location);
        });
        return out;
    }
    /** Every shop of {@code from} becomes {@code to}'s, off the maps until they list it; without anybody it has no owner. */
    public void transfer(UUID from, UUID to) {
        if (from == null) return;
        for (String location : locationsOf(from)) transferAt(location, to);
    }
    /** One shop changes hands. @return false when nothing is recorded there */
    public boolean transferAt(String location, UUID to) {
        if (!owners.containsKey(location)) return false;
        listed.remove(location);
        if (to == null) owners.remove(location);
        else owners.put(location, to);
        setDirty();
        return true;
    }
    public void forgetPlayer(UUID player) {
        if (player == null) return;
        boolean changed = owners.entrySet().removeIf(entry -> {
            if (!player.equals(entry.getValue())) return false;
            listed.remove(entry.getKey());
            return true;
        });
        if (changed) setDirty();
    }

    /** Data-subject export: the dimension and block position of every shop this player owns. */
    public JsonArray exportFor(UUID player) {
        JsonArray out = new JsonArray();
        owners.forEach((location, owner) -> {
            if (!owner.equals(player)) return;
            JsonObject row = describe(location);
            row.addProperty("listed_on_maps", listed.contains(location));
            out.add(row);
        });
        return out;
    }

    /** Splits a stored {@code dimension|packedPosition} key into readable coordinates. */
    static JsonObject describe(String location) {
        JsonObject row = new JsonObject();
        int separator = location.lastIndexOf('|');
        row.addProperty("dimension", separator < 0 ? location : location.substring(0, separator));
        if (separator < 0) return row;
        try {
            long packed = Long.parseLong(location.substring(separator + 1));
            row.addProperty("x", BlockPos.getX(packed));
            row.addProperty("y", BlockPos.getY(packed));
            row.addProperty("z", BlockPos.getZ(packed));
        } catch (NumberFormatException malformed) {
            // A key this build did not write; the dimension alone is still the subject's data.
        }
        return row;
    }

    /** The {@code dimension|packedPosition} key a shop at this position is stored and listed under. */
    public static String key(ServerLevel level, BlockPos pos) {
        return level.dimension().identifier() + "|" + pos.asLong();
    }

    /** {@code listed_on_maps} is optional and written only when true, so older saves load unchanged. */
    private record Row(String location, String owner, boolean listedOnMaps) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("location").forGetter(Row::location),
                Codec.STRING.fieldOf("owner").forGetter(Row::owner),
                Codec.BOOL.optionalFieldOf("listed_on_maps", false).forGetter(Row::listedOnMaps))
                .apply(instance, Row::new));
    }
    private List<Row> rows() {
        return owners.entrySet().stream().map(entry -> new Row(entry.getKey(), entry.getValue().toString(),
                listed.contains(entry.getKey()))).toList();
    }
    private static Codec<ShopOwnershipState> codec() {
        return Row.CODEC.listOf().optionalFieldOf("shops", List.of()).xmap(ShopOwnershipState::fromRows,
                ShopOwnershipState::rows).codec();
    }
    private static ShopOwnershipState fromRows(List<Row> rows) {
        ShopOwnershipState state = new ShopOwnershipState();
        for (Row row : new ArrayList<>(rows)) {
            try {
                state.owners.put(row.location(), UUID.fromString(row.owner()));
                if (row.listedOnMaps()) state.listed.add(row.location());
            } catch (IllegalArgumentException ignored) { }
        }
        return state;
    }
}
