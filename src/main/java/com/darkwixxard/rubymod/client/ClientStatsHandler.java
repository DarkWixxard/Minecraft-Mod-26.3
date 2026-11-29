package com.darkwixxard.rubymod.client;

import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.network.SyncStatsPacket;
import net.minecraft.client.Minecraft;

/**
 * Client-only: writes the values from {@link SyncStatsPacket} into the local player's capability.
 * Kept in its own class so the server never loads {@link Minecraft}.
 */
public final class ClientStatsHandler {
    private ClientStatsHandler() {
    }

    public static void apply(SyncStatsPacket packet) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            cap.setLevel(packet.level());
            cap.setExp(packet.exp());
            cap.setSkillPoints(packet.skillPoints());
            int[] skills = packet.skills();
            for (int i = 0; i < Skills.ALL.length && i < skills.length; i++) {
                cap.setSkillLevel(Skills.ALL[i], skills[i]);
            }
        });
    }
}
