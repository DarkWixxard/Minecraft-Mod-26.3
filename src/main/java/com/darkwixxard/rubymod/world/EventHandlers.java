package com.darkwixxard.rubymod.world;

import com.darkwixxard.rubymod.capability.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

/**
 * Event-Handler: Registrierung der Capability, Anhängen des Providers,
 * Sync beim Login/Respawn und Kopieren beim Clone (Tod/Dimensionwechsel).
 * Wendet außerdem die Attribut-Boni der Skills auf den Spieler an.
 */
@Mod.EventBusSubscriber(modid = EventHandlers.MODID)
public class EventHandlers {

    public static final String MODID = "rubymod";

    // --- Wirkung der Attribute pro ausgegebenem Skillpunkt (leicht anpassbar) ---
    // public, damit der StatsScreen exakt dieselben Werte anzeigt, die hier gesetzt werden.
    public static final double STRENGTH_PER_POINT  = 0.5;   // +0,5 Nahkampfschaden / Punkt
    public static final double DEXTERITY_PER_POINT = 0.02;  // +2% Lauftempo / Punkt (multiplikativ)
    public static final double ENDURANCE_PER_POINT = 2.0;   // +2 max. Leben (= 1 Herz) / Punkt
    public static final double LUCK_PER_POINT      = 0.5;   // +0,5 Glück / Punkt (beeinflusst Loot/Angeln)

    // Skills, die nicht über Attribute laufen (siehe events/SkillEffectEvents):
    public static final double MINING_PER_POINT     = 0.15; // +15% Abbau-Tempo / Punkt
    public static final int    MAGIC_POINTS_PER_BONUS = 4;  // alle 4 Punkte +1 Effektstärke
    public static final int    MAGIC_MAX_BONUS        = 3;  // maximal +3 Effektstärke

    // Feste UUIDs, damit der Modifier pro Attribut eindeutig ersetzbar ist
    private static final UUID STRENGTH_UUID  = UUID.fromString("d3a8f9e1-1111-4c01-9a01-000000000001");
    private static final UUID DEXTERITY_UUID = UUID.fromString("d3a8f9e1-2222-4c02-9a02-000000000002");
    private static final UUID ENDURANCE_UUID = UUID.fromString("d3a8f9e1-3333-4c03-9a03-000000000003");
    private static final UUID LUCK_UUID      = UUID.fromString("d3a8f9e1-4444-4c04-9a04-000000000004");

    /**
     * Rufe diese Methode einmal im CommonSetup (oder Mod-Konstruktor) auf,
     * damit die Capability registriert ist.
     */
    public static void registerCapabilities() {
        CapabilityManager.INSTANCE.register(
                IPlayerStats.class,
                new PlayerStatsStorage(),
                PlayerStats::new
        );
    }

    /**
     * Attach the capability provider to players.
     */
    @SubscribeEvent
    public static void attachCaps(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof PlayerEntity) {
            ResourceLocation key = new ResourceLocation(MODID, "player_stats");
            event.addCapability(key, new PlayerStatsProvider());
        }
    }

    /**
     * Beim Einloggen: Boni anwenden und authoritative Daten an den Client senden.
     */
    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getPlayer() instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) event.getPlayer();
            applyAttributeModifiers(player);
            syncTo(player);
        }
    }

    /**
     * Beim Clone (Tod oder Dimensionwechsel) die Capability-Daten kopieren.
     * Wichtig: beim Tod sind die Capabilities des Originals invalidiert, daher
     * vorher revive() aufrufen – sonst gingen die Stats beim Sterben verloren.
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) {
            event.getOriginal().revive();
        }
        event.getOriginal().getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(oldCap -> {
            event.getEntity().getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(newCap -> {
                newCap.deserializeNBT(oldCap.serializeNBT());
            });
        });
        // Boni auf das neue Entity anwenden und Werte syncen
        if (event.getPlayer() instanceof ServerPlayerEntity) {
            ServerPlayerEntity player = (ServerPlayerEntity) event.getPlayer();
            applyAttributeModifiers(player);
            syncTo(player);
        }
    }

    /**
     * Nach dem Respawn die Attribut-Boni erneut anwenden (die Attribute werden
     * beim Respawn zurückgesetzt) und Werte syncen.
     */
    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayerEntity)) {
            return;
        }
        ServerPlayerEntity player = (ServerPlayerEntity) event.getPlayer();

        // Echter Tod (nicht Rückkehr aus dem End): Todesstrafe anwenden
        if (!event.isEndConquered()) {
            int[] lostLevels = {0};
            player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
                int before = cap.getLevel();
                cap.applyDeathPenalty();
                lostLevels[0] = before - cap.getLevel();
            });
            if (lostLevels[0] > 0) {
                player.sendStatusMessage(new StringTextComponent(
                        TextFormatting.RED + "Du bist gestorben – " + lostLevels[0] + " Level verloren."), false);
            }
        }

        applyAttributeModifiers(player);
        syncTo(player);
    }

    /**
     * Schreibt die aktuellen (server-autoritativen) Stats an den Client des Spielers.
     */
    public static void syncTo(ServerPlayerEntity player) {
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int[] skills = new int[Skills.ALL.length];
            for (int i = 0; i < Skills.ALL.length; i++) {
                skills[i] = cap.getSkillLevel(Skills.ALL[i]);
            }
            ModNetwork.CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> player),
                    new SyncStatsPacket(cap.getLevel(), cap.getExp(), cap.getSkillPoints(), skills)
            );
        });
    }

    /**
     * Vergibt XP serverseitig, meldet einen eventuellen Level-Up (Actionbar + Sound)
     * und synchronisiert die Werte zum Client. Zentrale Stelle für alle XP-Quellen.
     */
    public static void awardXp(ServerPlayerEntity player, int amount) {
        if (amount <= 0) return;
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            int before = cap.getLevel();
            cap.addExp(amount);
            int gained = cap.getLevel() - before;
            if (gained > 0) {
                // Chat-Nachricht (bleibt im Verlauf stehen) + kurzer Actionbar-Hinweis
                player.sendStatusMessage(new StringTextComponent(
                        TextFormatting.GREEN + "Level up! Du bist jetzt Level " + cap.getLevel()
                                + " (+" + gained + " Skillpunkt" + (gained == 1 ? "" : "e") + ")"), false);
                player.sendStatusMessage(new StringTextComponent(
                        TextFormatting.GOLD + "Level " + cap.getLevel() + "!"), true);

                // Sound
                player.world.playSound(null, player.getPosX(), player.getPosY(), player.getPosZ(),
                        SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1.0F, 1.0F);

                // Partikel um den Spieler herum
                if (player.world instanceof ServerWorld) {
                    ServerWorld sw = (ServerWorld) player.world;
                    sw.spawnParticle(ParticleTypes.TOTEM_OF_UNDYING,
                            player.getPosX(), player.getPosYEye(), player.getPosZ(),
                            30, 0.4D, 0.6D, 0.4D, 0.15D);
                    sw.spawnParticle(ParticleTypes.HAPPY_VILLAGER,
                            player.getPosX(), player.getPosY() + 1.0D, player.getPosZ(),
                            15, 0.5D, 0.8D, 0.5D, 0.0D);
                }
            }
            syncTo(player);
        });
    }

    /**
     * Wendet die Attribut-Boni der drei Skills auf den Spieler an. Idempotent:
     * vorhandene Modifier werden vorher entfernt und passend neu gesetzt. Muss
     * bei Login, Respawn/Clone und nach dem Ausgeben eines Skillpunkts laufen.
     */
    public static void applyAttributeModifiers(ServerPlayerEntity player) {
        player.getCapability(PlayerStatsProvider.PLAYER_STATS).ifPresent(cap -> {
            applyOne(player, "generic.attack_damage", STRENGTH_UUID, "rubymod.strength",
                    cap.getSkillLevel(Skills.STRENGTH) * STRENGTH_PER_POINT, AttributeModifier.Operation.ADDITION);
            applyOne(player, "generic.movement_speed", DEXTERITY_UUID, "rubymod.dexterity",
                    cap.getSkillLevel(Skills.DEXTERITY) * DEXTERITY_PER_POINT, AttributeModifier.Operation.MULTIPLY_TOTAL);
            applyOne(player, "generic.max_health", ENDURANCE_UUID, "rubymod.endurance",
                    cap.getSkillLevel(Skills.ENDURANCE) * ENDURANCE_PER_POINT, AttributeModifier.Operation.ADDITION);
            applyOne(player, "generic.luck", LUCK_UUID, "rubymod.luck",
                    cap.getSkillLevel(Skills.LUCK) * LUCK_PER_POINT, AttributeModifier.Operation.ADDITION);
        });
    }

    private static void applyOne(ServerPlayerEntity player, String attributeKey, UUID id, String name,
                                 double amount, AttributeModifier.Operation op) {
        // Attribut über seine mapping-unabhängige Registry-ID holen
        Attribute attribute = ForgeRegistries.ATTRIBUTES.getValue(new ResourceLocation("minecraft", attributeKey));
        if (attribute == null) {
            return;
        }
        ModifiableAttributeInstance inst = player.getAttribute(attribute);
        if (inst == null) {
            return;
        }
        AttributeModifier existing = inst.getModifier(id);
        if (existing != null) {
            inst.removeModifier(existing);
        }
        if (amount != 0.0D) {
            inst.applyNonPersistentModifier(new AttributeModifier(id, name, amount, op));
        }
    }
}