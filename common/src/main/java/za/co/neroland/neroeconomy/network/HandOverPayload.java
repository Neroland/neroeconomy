package za.co.neroland.neroeconomy.network;

import java.util.UUID;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import za.co.neroland.neroeconomy.NeroEconomyCommon;

/**
 * The player asks to hand the shop or Auto-Trader they have open to one of their companies, or to
 * take it back from a company. The server checks their role again and acts once per request id.
 *
 * @param takeBack whether the block comes back to the sender; {@code company} is then ignored
 */
public record HandOverPayload(int containerId, UUID requestId, boolean takeBack, UUID company)
        implements CustomPacketPayload {
    public static final Type<HandOverPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(NeroEconomyCommon.MOD_ID, "hand_over"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HandOverPayload> STREAM_CODEC =
            StreamCodec.of(HandOverPayload::write, HandOverPayload::read);

    private static void write(RegistryFriendlyByteBuf buf, HandOverPayload value) {
        buf.writeVarInt(value.containerId);
        buf.writeUUID(value.requestId);
        buf.writeBoolean(value.takeBack);
        buf.writeUUID(value.company);
    }

    private static HandOverPayload read(RegistryFriendlyByteBuf buf) {
        return new HandOverPayload(buf.readVarInt(), buf.readUUID(), buf.readBoolean(), buf.readUUID());
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
