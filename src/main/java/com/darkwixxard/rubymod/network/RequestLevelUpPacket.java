package com.darkwixxard.rubymod.network;

import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.world.EventHandlers;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraftforge.event.network.CustomPayloadEvent;

/**
 * Sent from the client (StatsScreen) to the server: spend one skill point on {@code action},
 * or - for {@link #GIVE_XP_DEMO} - get some demo XP (only in creative mode or as OP).
 * The server checks everything itself, the client only asks.
 */
public record RequestLevelUpPacket(String action) {

    public static final String GIVE_XP_DEMO = "give_xp_30";
    private static final int DEMO_XP = 30;

    public static final StreamCodec<RegistryFriendlyByteBuf, RequestLevelUpPacket> STREAM_CODEC =
            ByteBufCodecs.stringUtf8(64).map(RequestLevelUpPacket::new, RequestLevelUpPacket::action).cast();

    // Runs on the server's main thread
    public static void handle(RequestLevelUpPacket packet, CustomPayloadEvent.Context context) {
        var player = context.getSender();
        context.setPacketHandled(true);
        if (player == null) {
            return;
        }

        if (GIVE_XP_DEMO.equals(packet.action)) {
            if (EventHandlers.canUseDemoXp(player)) { // otherwise everybody could cheat XP
                EventHandlers.awardXp(player, DEMO_XP);
            }
            return;
        }

        if (!Skills.isValid(packet.action)) {
            return;
        }
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            if (cap.trySpendSkillPoint(packet.action)) {
                EventHandlers.applyAttributeModifiers(player);
                EventHandlers.syncTo(player);
            }
        });
    }
}
