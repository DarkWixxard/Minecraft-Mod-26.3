package com.darkwixxard.rubymod.events;

import com.darkwixxard.rubymod.RubyMod;
import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.world.EventHandlers;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Skills, die nicht über Attribute laufen: Mining (Abbau-Tempo) und Magic (stärkere positive Effekte).
 */
@Mod.EventBusSubscriber(modid = RubyMod.MODID)
public final class SkillEffectEvents {
    private static boolean boostingEffect = false;

    private SkillEffectEvents() {
    }

    /** mining: schnelleres Abbauen. Läuft auf Client und Server (der Client bekommt die Werte per Sync). */
    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        event.getEntity().getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int mining = cap.getSkillLevel(Skills.MINING);
            if (mining > 0) {
                float factor = 1.0F + (float) (mining * EventHandlers.MINING_PER_POINT);
                event.setNewSpeed(event.getNewSpeed() * factor);
            }
        });
    }

    /** magic: positive Effekte wirken stärker (höhere Stufe). */
    @SubscribeEvent
    public static void onEffectAdded(MobEffectEvent.Added event) {
        if (boostingEffect) {
            return; // unser eigener verstärkter Effekt -> nicht nochmal verstärken
        }
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        MobEffectInstance eff = event.getEffectInstance();
        if (!eff.getEffect().value().isBeneficial()) {
            return; // nur positive Effekte verstärken
        }
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int magic = cap.getSkillLevel(Skills.MAGIC);
            int bonus = Math.min(magic / EventHandlers.MAGIC_POINTS_PER_BONUS, EventHandlers.MAGIC_MAX_BONUS);
            if (bonus <= 0) {
                return;
            }
            MobEffectInstance boosted = new MobEffectInstance(eff.getEffect(), eff.getDuration(),
                    eff.getAmplifier() + bonus, eff.isAmbient(), eff.isVisible(), eff.showIcon());

            // Das Event feuert mitten in addEffect(): ein direktes addEffect() hier würde danach
            // wieder vom Original überschrieben. Daher erst im nächsten Server-Task anwenden.
            MinecraftServer server = player.level().getServer();
            server.schedule(server.wrapRunnable(() -> {
                if (!player.isAlive()) {
                    return;
                }
                boostingEffect = true;
                try {
                    player.addEffect(boosted);
                } finally {
                    boostingEffect = false;
                }
            }));
        });
    }
}
