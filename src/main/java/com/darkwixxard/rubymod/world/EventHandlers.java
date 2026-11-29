package com.darkwixxard.rubymod.world;

import com.darkwixxard.rubymod.RubyMod;
import com.darkwixxard.rubymod.capability.PlayerStatsProvider;
import com.darkwixxard.rubymod.capability.Skills;
import com.darkwixxard.rubymod.network.ModNetworking;
import com.darkwixxard.rubymod.network.SyncStatsPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Event-Handler: Anhängen der Capability, Sync beim Login/Respawn und Kopieren beim Clone (Tod/Dimensionswechsel).
 * Wendet außerdem die Attribut-Boni der Skills auf den Spieler an und vergibt XP.
 * (Die Capability selbst wird über {@code @AutoRegisterCapability} an {@code IPlayerStats} registriert.)
 */
@Mod.EventBusSubscriber(modid = RubyMod.MODID)
public final class EventHandlers {

    // --- Wirkung der Attribute pro ausgegebenem Skillpunkt (leicht anpassbar) ---
    public static final double STRENGTH_PER_POINT  = 0.5;   // +0,5 Nahkampfschaden / Punkt
    public static final double DEXTERITY_PER_POINT = 0.02;  // +2% Lauftempo / Punkt (multiplikativ)
    public static final double ENDURANCE_PER_POINT = 2.0;   // +2 max. Leben (= 1 Herz) / Punkt
    public static final double LUCK_PER_POINT      = 0.5;   // +0,5 Glück / Punkt (beeinflusst Loot/Angeln)

    // Skills, die nicht über Attribute laufen (siehe events/SkillEffectEvents):
    public static final double MINING_PER_POINT       = 0.15; // +15% Abbau-Tempo / Punkt
    public static final int    MAGIC_POINTS_PER_BONUS = 4;    // alle 4 Punkte +1 Effektstärke
    public static final int    MAGIC_MAX_BONUS        = 3;    // maximal +3 Effektstärke

    // Feste IDs, damit der Modifier pro Attribut eindeutig ersetzbar ist
    private static final Identifier PLAYER_STATS_KEY = Identifier.fromNamespaceAndPath(RubyMod.MODID, "player_stats");
    private static final Identifier STRENGTH_ID  = Identifier.fromNamespaceAndPath(RubyMod.MODID, "skill_strength");
    private static final Identifier DEXTERITY_ID = Identifier.fromNamespaceAndPath(RubyMod.MODID, "skill_dexterity");
    private static final Identifier ENDURANCE_ID = Identifier.fromNamespaceAndPath(RubyMod.MODID, "skill_endurance");
    private static final Identifier LUCK_ID      = Identifier.fromNamespaceAndPath(RubyMod.MODID, "skill_luck");

    private EventHandlers() {
    }

    /** Hängt den Capability-Provider an alle Spieler (Client und Server). */
    @SubscribeEvent
    public static void attachCaps(AttachCapabilitiesEvent.Entities event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(PLAYER_STATS_KEY, new PlayerStatsProvider());
        }
    }

    /** Beim Einloggen: Boni anwenden und die server-autoritativen Daten an den Client senden. */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            applyAttributeModifiers(player);
            syncTo(player);
        }
    }

    /**
     * Beim Clone (Tod oder Rückkehr aus dem End) die Capability-Daten kopieren.
     * Beim Tod sind die Capabilities des alten Spielers bereits invalidiert, daher vorher
     * reviveCaps() aufrufen – sonst gingen die Stats beim Sterben verloren.
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        original.reviveCaps();
        original.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(oldCap ->
                event.getEntity().getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(newCap ->
                        newCap.deserializeNBT(oldCap.serializeNBT())));
        original.invalidateCaps();
    }

    /**
     * Nach dem Respawn ggf. die Todesstrafe anwenden, die Attribut-Boni erneut setzen
     * (der neue Spieler startet mit frischen Attributen) und die Werte syncen.
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }

        // Echter Tod (nicht Rückkehr aus dem End): Todesstrafe anwenden
        if (!event.isEndConquered()) {
            int[] lostLevels = {0};
            player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
                int before = cap.getLevel();
                cap.applyDeathPenalty();
                lostLevels[0] = before - cap.getLevel();
            });
            if (lostLevels[0] > 0) {
                player.sendSystemMessage(Component.literal(
                        "Du bist gestorben – " + lostLevels[0] + " Level verloren.").withStyle(ChatFormatting.RED));
            }
            applyAttributeModifiers(player);
            player.setHealth(player.getMaxHealth()); // mit vollem (ggf. erhöhtem) Leben respawnen
        } else {
            applyAttributeModifiers(player);
        }

        syncTo(player);
    }

    /**
     * Beim Dimensionswechsel (Nether/End) erstellt der Client einen neuen Spieler mit leeren Stats.
     * Daher die Werte erneut senden, sonst zeigt die GUI Level 1 / 0 Skillpunkte.
     */
    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            syncTo(player);
        }
    }

    /** Darf der Spieler den Demo-XP-Button benutzen? Kreativmodus oder OP (Einzelspieler mit Cheats). */
    public static boolean canUseDemoXp(Player player) {
        return player.isCreative() || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    /** Spieler, die einen Mob töten, bekommen XP (abhängig vom max. Leben des Mobs). */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim instanceof Player) {
            return;
        }
        if (event.getSource().getEntity() instanceof ServerPlayer killer) {
            awardXp(killer, Math.max(1, Math.round(victim.getMaxHealth() / 2.0F)));
        }
    }

    /** Schreibt die aktuellen (server-autoritativen) Stats an den Client des Spielers. */
    public static void syncTo(ServerPlayer player) {
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int[] skills = new int[Skills.ALL.length];
            for (int i = 0; i < Skills.ALL.length; i++) {
                skills[i] = cap.getSkillLevel(Skills.ALL[i]);
            }
            ModNetworking.sendToPlayer(new SyncStatsPacket(cap.getLevel(), cap.getExp(), cap.getSkillPoints(), skills), player);
        });
    }

    /**
     * Vergibt XP serverseitig, meldet einen eventuellen Level-Up (Chat + Actionbar + Sound + Partikel)
     * und synchronisiert die Werte zum Client. Zentrale Stelle für alle XP-Quellen.
     */
    public static void awardXp(ServerPlayer player, int amount) {
        if (amount <= 0) return;
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int before = cap.getLevel();
            cap.addExp(amount);
            int gained = cap.getLevel() - before;
            if (gained > 0) {
                // Chat-Nachricht (bleibt im Verlauf stehen) + kurzer Actionbar-Hinweis
                player.sendSystemMessage(Component.literal(
                        "Level up! Du bist jetzt Level " + cap.getLevel()
                                + " (+" + gained + " Skillpunkt" + (gained == 1 ? "" : "e") + ")").withStyle(ChatFormatting.GREEN));
                player.sendOverlayMessage(Component.literal("Level " + cap.getLevel() + "!").withStyle(ChatFormatting.GOLD));

                ServerLevel level = player.level();
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
                level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING,
                        player.getX(), player.getEyeY(), player.getZ(),
                        30, 0.4D, 0.6D, 0.4D, 0.15D);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        player.getX(), player.getY() + 1.0D, player.getZ(),
                        15, 0.5D, 0.8D, 0.5D, 0.0D);
            }
        });
        syncTo(player);
    }

    /**
     * Wendet die Attribut-Boni der Skills auf den Spieler an. Idempotent: vorhandene Modifier
     * werden ersetzt bzw. entfernt. Muss bei Login, Respawn und nach jeder Skill-Änderung laufen.
     */
    public static void applyAttributeModifiers(ServerPlayer player) {
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            applyOne(player, Attributes.ATTACK_DAMAGE, STRENGTH_ID,
                    cap.getSkillLevel(Skills.STRENGTH) * STRENGTH_PER_POINT, AttributeModifier.Operation.ADD_VALUE);
            applyOne(player, Attributes.MOVEMENT_SPEED, DEXTERITY_ID,
                    cap.getSkillLevel(Skills.DEXTERITY) * DEXTERITY_PER_POINT, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            applyOne(player, Attributes.MAX_HEALTH, ENDURANCE_ID,
                    cap.getSkillLevel(Skills.ENDURANCE) * ENDURANCE_PER_POINT, AttributeModifier.Operation.ADD_VALUE);
            applyOne(player, Attributes.LUCK, LUCK_ID,
                    cap.getSkillLevel(Skills.LUCK) * LUCK_PER_POINT, AttributeModifier.Operation.ADD_VALUE);
        });
        // Leben nicht über dem (evtl. gesunkenen) Maximum lassen
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void applyOne(ServerPlayer player, Holder<Attribute> attribute, Identifier id,
                                 double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        if (amount == 0.0D) {
            inst.removeModifier(id);
        } else {
            // permanent = wird mit dem Spieler gespeichert, damit erhöhtes Leben beim Einloggen erhalten bleibt
            inst.addOrReplacePermanentModifier(new AttributeModifier(id, amount, op));
        }
    }
}
