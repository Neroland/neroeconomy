package za.co.neroland.neroeconomy.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.company.CompanyNames;
import za.co.neroland.neroeconomy.shop.OwnerAccess;

/**
 * Who the open shop or Auto-Trader belongs to, as far as that is public: the name of the company,
 * never of a person. Its owner is also sent the companies of their own they could hand it to.
 *
 * @param company the owning company's name, or empty when the block belongs to a player or nobody
 * @param targets the viewer's own companies; empty for everybody but the block's personal owner
 */
public record OwnerStatePayload(int containerId, String company, List<Target> targets) implements CustomPacketPayload {
    /** One company the viewer may hand the block to. */
    public record Target(UUID id, String name) { }

    public static final Type<OwnerStatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "owner_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OwnerStatePayload> STREAM_CODEC =
            StreamCodec.of(OwnerStatePayload::write, OwnerStatePayload::read);

    public OwnerStatePayload {
        targets = List.copyOf(targets);
    }

    public static OwnerStatePayload none() { return new OwnerStatePayload(0, "", List.of()); }

    private static void write(RegistryFriendlyByteBuf buf, OwnerStatePayload value) {
        buf.writeVarInt(value.containerId);
        buf.writeUtf(NeroEconomyNetwork.clip(value.company, CompanyNames.MAX), CompanyNames.MAX);
        int count = Math.min(value.targets.size(), OwnerAccess.MOST_TARGETS);
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            buf.writeUUID(value.targets.get(i).id());
            buf.writeUtf(NeroEconomyNetwork.clip(value.targets.get(i).name(), CompanyNames.MAX), CompanyNames.MAX);
        }
    }

    private static OwnerStatePayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        String company = buf.readUtf(CompanyNames.MAX);
        int count = Math.max(0, Math.min(buf.readVarInt(), OwnerAccess.MOST_TARGETS));
        List<Target> targets = new ArrayList<>(count);
        for (int i = 0; i < count; i++) targets.add(new Target(buf.readUUID(), buf.readUtf(CompanyNames.MAX)));
        return new OwnerStatePayload(containerId, company, targets);
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
