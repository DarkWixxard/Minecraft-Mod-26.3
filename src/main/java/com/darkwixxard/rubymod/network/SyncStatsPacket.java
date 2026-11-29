package com.darkwixxard.rubymod.network;

import com.darkwixxard.rubymod.client.ClientStatsHandler;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraftforge.event.network.CustomPayloadEvent;

/**
 * Sent from the server to a player's client whenever that player's level/skill data changes,
 * so the client has the same values (needed e.g. for the mining speed bonus and any UI).
 */
public record SyncStatsPacket(int level, int exp, int skillPoints, int[] skills) {

    public static final StreamCodec<RegistryFriendlyByteBuf, SyncStatsPacket> STREAM_CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeVarInt(packet.level);
                buf.writeVarInt(packet.exp);
                buf.writeVarInt(packet.skillPoints);
                buf.writeVarIntArray(packet.skills);
            },
            buf -> new SyncStatsPacket(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarIntArray())
    );

    // Runs on the client's main thread
    public static void handle(SyncStatsPacket packet, CustomPayloadEvent.Context context) {
        ClientStatsHandler.apply(packet);
        context.setPacketHandled(true);
    }
}
