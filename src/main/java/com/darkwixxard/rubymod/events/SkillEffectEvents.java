package com.darkwixxard.rubymod.events;

import com.darkwixxard.rubymod.RubyMod;
import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = RubyMod.MODID)
public class SkillEffectEvents {
    private static boolean boostingEffect = false;

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        PlayerEntity player = event.getPlayer();
        if(player == null) return;
    }
    player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
        int mining = cap.getSkillLevel(Skills.MINING);
        if (mining > 0) {
            float factor = 1.0F + (float) (mining * EventHandlers.MINING_PER_POINT);
            event.setNewSpeed(event.getNewSpeed() * factor);
        }
    });
}

    /** magic: positive Effekte wirken stärker (höhere Stufe). */
    @SubscribeEvent
    public static void onPotionAdded(PotionEvent.PotionAddedEvent event) {
        if (SkillEffectEvents.boostingEffect) {
            return; // unser eigener verstärkter Effekt -> nicht nochmal verstärken
        }
        if (!(event.getEntityLiving() instanceof ServerPlayerEntity)) {
            return;
        }
        ServerPlayerEntity player = (ServerPlayerEntity) event.getEntityLiving();
        EffectInstance eff = event.getPotionEffect();
        if (eff == null || eff.getPotion().getEffectType() != EffectType.BENEFICIAL) {
            return; // nur positive Effekte verstärken
        }
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int magic = cap.getSkillLevel(Skills.MAGIC);
            if (magic <= 0) {
                return;
            }
            int bonus = Math.min(magic / EventHandlers.MAGIC_POINTS_PER_BONUS, EventHandlers.MAGIC_MAX_BONUS);
            if (bonus <= 0) {
                return;
            }
            int newAmplifier = eff.getAmplifier() + bonus;
            boostingEffect = true;
            try {
                player.addPotionEffect(new EffectInstance(eff.getPotion(), eff.getDuration(), newAmplifier));
            } finally {
                boostingEffect = false;
            }
        });
    }
}
