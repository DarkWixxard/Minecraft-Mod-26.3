package com.darkwixxard.rubymod.entity.custom;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.util.GeckoLibUtil;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UlyssanDragonEntity extends Monster implements GeoEntity {               // The Dragon is an enemy Mob
    private static RawAnimation play(String name) {
        return RawAnimation.begin().thenPlay("animation.ulyssan_dragon." + name);
    }

    private static RawAnimation loop(String name) {
        return RawAnimation.begin().thenLoop("animation.ulyssan_dragon." + name);
    }

    private static RawAnimation hold(String name) {
        return RawAnimation.begin().thenPlayAndHold("animation.ulyssan_dragon." + name);
    }

    // ---------- Ground movement ----------
    private static final RawAnimation IDLE = loop("idle_calm");
    private static final RawAnimation IDLE_ALERT = loop("idle_alert");       // a player is close, but no fight yet
    private static final RawAnimation IDLE_AGGRO = loop("idle_aggro");
    private static final RawAnimation WALK = loop("walk_calm");
    private static final RawAnimation WALK_PROWL = loop("walk_prowl");       // sneaking around a nearby player
    private static final RawAnimation RUN = loop("run_charge");
    private static final RawAnimation TURN_LEFT = loop("turn_left");         // turning on the spot
    private static final RawAnimation TURN_RIGHT = loop("turn_right");

    // ---------- Flying ----------
    private static final RawAnimation FLY_HOVER = loop("fly_hover");
    private static final RawAnimation FLY_CRUISE = loop("fly_cruise");
    private static final RawAnimation FLY_DIVE = loop("fly_dive");
    private static final RawAnimation FLY_GLIDE = loop("fly_glide");
    private static final RawAnimation FLY_BANK_LEFT = loop("fly_bank_left");
    private static final RawAnimation FLY_BANK_RIGHT = loop("fly_bank_right");
    private static final RawAnimation TAKEOFF = play("fly_takeoff");
    private static final RawAnimation LAND = play("fly_land");

    // ---------- Special states (played by the movement controller) ----------
    private static final RawAnimation SPAWN_INTRO = play("spawn_intro");
    private static final RawAnimation SLEEP_CURLED = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.sleep_coil_down").thenLoop("animation.ulyssan_dragon.sleep_loop_curled");
    private static final RawAnimation SLEEP_TUCKED = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.sleep_coil_down").thenLoop("animation.ulyssan_dragon.sleep_loop_tucked");
    private static final RawAnimation SLEEP_DOZE = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.sleep_coil_down").thenLoop("animation.ulyssan_dragon.sleep_doze");
    private static final RawAnimation SLEEP_WAKE = play("sleep_wake");
    private static final RawAnimation FALL_TUMBLE = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.fall_stagger").thenLoop("animation.ulyssan_dragon.fall_tumble");
    private static final RawAnimation FALL_SPIRAL = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.fall_stagger").thenLoop("animation.ulyssan_dragon.fall_spiral");
    private static final RawAnimation FALL_IMPACT = RawAnimation.begin()
            .thenPlay("animation.ulyssan_dragon.fall_impact").thenPlay("animation.ulyssan_dragon.fall_recover");

    // ---------- Death ----------
    private static final RawAnimation DEATH = hold("death_ground");
    private static final RawAnimation DEATH_AIR = hold("death_air");
    private static final RawAnimation DEATH_FROZEN = hold("death_frozen");
    private static final RawAnimation DEATH_SHATTER = hold("death_shatter");

    // ---------- Attacks & reactions (played by the action controller on top) ----------
    private static final RawAnimation BITE = play("attack_bite");
    private static final RawAnimation BITE_DOUBLE = play("attack_bite_double");
    private static final RawAnimation CLAW = play("attack_claw_left");
    private static final RawAnimation CLAW_RIGHT = play("attack_claw_right");
    private static final RawAnimation CLAW_SLAM = play("attack_claw_slam");
    private static final RawAnimation TAIL = play("attack_tail_sweep");
    private static final RawAnimation TAIL_SLAM = play("attack_tail_slam");
    private static final RawAnimation STOMP = play("attack_stomp");
    private static final RawAnimation WING_BUFFET = play("attack_wing_buffet");
    private static final RawAnimation AIR_DIVE_BITE = play("attack_air_dive_bite");
    private static final RawAnimation AIR_SLASH_LEFT = play("attack_air_wing_slash_left");
    private static final RawAnimation AIR_SLASH_RIGHT = play("attack_air_wing_slash_right");
    private static final RawAnimation HURT = play("hurt_light");
    private static final RawAnimation HURT_HEAVY = play("hurt_heavy");
    private static final RawAnimation ENRAGE = play("enrage_roar");
    private static final RawAnimation STEP_BACK = play("step_back");

    private static final String[] GROUND_ATTACKS = {
            "bite", "bite_double", "claw", "claw_right", "claw_slam", "tail", "tail_slam", "stomp", "wing_buffet"};
    private static final String[] AIR_ATTACKS = {"air_dive_bite", "air_slash_left", "air_slash_right"};

    // ---------- Spells ----------
    // animation, length in ticks (20 ticks = 1 second), usable in the air?, played on top of the flying animation?
    private enum Spell {
        ROAR("roar", 48, false, false),
        ICE_BREATH("cast_ice_breath", 68, false, false),
        ICE_BREATH_SWEEP("cast_ice_breath_sweep", 68, false, false),
        ICE_BREATH_AIR("cast_ice_breath_air", 66, true, true),
        ICE_BEAM("cast_ice_beam_vertical", 68, false, false),
        FREEZING("cast_freezing", 60, false, false),
        FROST_HALO("cast_frost_halo", 56, false, false),
        ICE_ARMOR("cast_ice_armor", 40, false, false),
        SNOWSTORM("cast_snowstorm", 68, false, false),
        WIND_CONTROL("cast_wind_control", 34, true, false);

        final RawAnimation animation;
        final int ticks;
        final boolean inAir;
        final boolean overlay;

        Spell(String anim, int ticks, boolean inAir, boolean overlay) {
            this.animation = play(anim);
            this.ticks = ticks;
            this.inAir = inAir;
            this.overlay = overlay;
        }
    }

    // What the dragon is doing right now (sent to every player so the animations know it)
    private static final int PHASE_NONE = 0;
    private static final int PHASE_INTRO = 1;
    private static final int PHASE_SLEEP = 2;
    private static final int PHASE_WAKING = 3;
    private static final int PHASE_FALLING = 4;
    private static final int PHASE_STUNNED = 5;
    private static final int PHASE_CASTING = 6;

    private static final int DEATH_GROUND = 0;
    private static final int DEATH_IN_AIR = 1;
    private static final int DEATH_FROZE = 2;
    private static final int DEATH_SHATTERED = 3;

    // Is the dragon flying? "Synched" = the server sends the value to every player, so the animations know it
    private static final EntityDataAccessor<Boolean> FLYING =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> PHASE =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SPELL =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> SLEEP_VARIANT =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DEATH_TYPE =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> ALERT =
            SynchedEntityData.defineId(UlyssanDragonEntity.class, EntityDataSerializers.BOOLEAN);

    // Movement "brains": one for walking, one for flying. We swap them on takeoff / landing
    private final MoveControl groundMoveControl;
    private final PathNavigation groundNavigation;
    private final FlyingMoveControl<UlyssanDragonEntity> flyingMoveControl;
    private final FlyingPathNavigation flyingNavigation;
    private int flightTicks;     // how long the dragon has been in the air
    private boolean enraged;     // has already roared at half health

    // Server-only timers
    private int phaseTicks;          // how long the current phase has been running
    private int spellCooldown = 100; // ticks until the next spell
    private int sleepCooldown = 600;
    private int stepBackCooldown;
    private int fallCooldown;
    private boolean hadTarget;       // to roar when a fight starts
    private float castYaw;           // direction at the start of a breath attack
    private Vec3 beamTarget;         // where the vertical ice beam will hit

    // Arrows stuck in the dragon. They "ride" the dragon, so Minecraft moves them along on server and client.
    // Value = {forward, sideways, up, yaw relative to the body, pitch}
    private static final int MAX_STUCK_ARROWS = 32;
    private final Map<Entity, float[]> stuckArrows = new HashMap<>();

    public static final String BOSS_BAR_NAME = "bossbar.rubymod.ulyssan_dragon";

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            Mth.createInsecureUUID(this.random),
            Component.translatable(BOSS_BAR_NAME),
            BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS);

    // In GeckoLib 5.5.7, the method isn't called `createAnimatableInstanceCache`, but rather: createInstanceCache
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    // Extra hitboxes (width, height, damage multiplier)
    private final UlyssanDragonPart head = new UlyssanDragonPart(this, 2.0F, 1.7F, 1.5F);
    private final UlyssanDragonPart neck = new UlyssanDragonPart(this, 1.0F, 1.2F, 1.0F);
    private final UlyssanDragonPart tail1 = new UlyssanDragonPart(this, 1.1F, 1.2F, 1.0F);
    private final UlyssanDragonPart tail2 = new UlyssanDragonPart(this, 0.9F, 0.9F, 1.0F);
    private final UlyssanDragonPart tail3 = new UlyssanDragonPart(this, 1.0F, 0.8F, 1.0F);
    private final UlyssanDragonPart wingLeft = new UlyssanDragonPart(this, 3.0F, 2.0F, 0.5F);
    private final UlyssanDragonPart wingRight = new UlyssanDragonPart(this, 3.0F, 2.0F, 0.5F);
    private final UlyssanDragonPart[] parts = {head, neck, tail1, tail2, tail3, wingLeft, wingRight};


    ///Der Konstruktor ist die Methode, die genauso heißt wie die Klasse und keinen Rückgabetyp hat,
    /// also kein void, int oder Ähnliches. Er läuft, sobald ein neuer Drache erschaffen wird,
    /// zum Beispiel beim Spawnen oder mit /summon.

    public UlyssanDragonEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.groundMoveControl = this.moveControl;
        this.groundNavigation = this.navigation;
        this.flyingMoveControl = new FlyingMoveControl<>(this, 10, true);
        this.flyingNavigation = new FlyingPathNavigation(this, level);
    }

    @Override
    public boolean isMultipartEntity() {
        return true;
    }

    @Override
    public PartEntity<?>[] getParts() {
        return this.parts;
    }

    // Each part needs its own ID immediately following the dragon's ID (just like with the Ender Dragon)
    @Override
    public void setId(int id) {
        super.setId(id);
        for (int i = 0; i < this.parts.length; i++) {
            this.parts[i].setId(id + i + 1);
        }
    }

    // Plays the intro animation when the dragon is spawned (spawn egg, /summon, natural spawn)
    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        this.setPhase(PHASE_INTRO);
        return super.finalizeSpawn(level, difficulty, reason, groupData);
    }

    // Flies around without a target; after ~20 seconds it flies down to land
    private class DragonFlyAroundGoal extends Goal {
        private double wantedX, wantedY, wantedZ;

        DragonFlyAroundGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return isFlying() && getTarget() == null && !isBusy();
        }

        @Override
        public void start() {
            this.pickNewPoint();
        }

        @Override
        public void tick() {
            boolean reached = distanceToSqr(wantedX, wantedY, wantedZ) < 3 * 3;
            if (reached || random.nextInt(200) == 0) {
                this.pickNewPoint();
            }
            // FlyingMoveControl forgets the target after each tick, so we set it every tick
            getMoveControl().setWantedPosition(wantedX, wantedY, wantedZ, 1.0);
        }

        private void pickNewPoint() {
            wantedX = getX() + (random.nextDouble() * 2 - 1) * 20;
            wantedZ = getZ() + (random.nextDouble() * 2 - 1) * 20;
            double ground = level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) wantedX, (int) wantedZ);
            boolean wantsToLand = flightTicks > 400 && random.nextInt(3) == 0;
            wantedY = wantsToLand ? ground : ground + 8 + random.nextInt(10);   // land or stay 8-17 blocks high
        }
    }

    // While sleeping, casting, stunned ... the dragon doesn't walk, fly around or attack
    private class DragonBusyGoal extends Goal {
        DragonBusyGoal() {
            this.setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK, Goal.Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return isBusy();
        }

        @Override
        public void start() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            getNavigation().stop();
            int phase = getPhase();
            if (phase != PHASE_FALLING) {
                // stand (or hover) still
                Vec3 motion = getDeltaMovement();
                setDeltaMovement(motion.x * 0.5, isFlying() ? motion.y * 0.5 : motion.y, motion.z * 0.5);
            }
            LivingEntity target = getTarget();
            if (phase == PHASE_CASTING && target != null) {
                getLookControl().setLookAt(target, 10.0F, 40.0F);
            }
        }
    }

    // Moves the hitboxes along with the dragon every tick
    @Override
    public void aiStep() {
        super.aiStep();
        //             Part        front  sideways up  (blocks, starting from the dragon's feet)
        this.placePart(this.head,       2.1,  0.0, 2.9);
        this.placePart(this.neck,       1.1,  0.0, 2.3);
        this.placePart(this.tail1,     -2.9,  0.0, 1.2);
        this.placePart(this.tail2,     -4.2,  0.0, 0.9);
        this.placePart(this.tail3,     -5.5,  0.0, 0.5);
        this.placePart(this.wingLeft,  -1.8,  3.2, 1.2);
        this.placePart(this.wingRight, -1.8, -3.2, 1.2);
    }

    private void placePart(UlyssanDragonPart part, double forward, double side, double up) {
        double yaw = Math.toRadians(this.yBodyRot);
        double forwardX = -Math.sin(yaw);   // Direction in which the body is facing
        double forwardZ = Math.cos(yaw);
        double sideX = forwardZ;            // 90° to it = to the left of the kite
        double sideZ = -forwardX;

        double oldX = part.getX(), oldY = part.getY(), oldZ = part.getZ();
        part.setPos(this.getX() + forwardX * forward + sideX * side,
                this.getY() + up,
                this.getZ() + forwardZ * forward + sideZ * side);
        // Remember the previous position so that the hitbox moves smoothly
        part.xo = oldX;  part.yo = oldY;  part.zo = oldZ;
        part.xOld = oldX; part.yOld = oldY; part.zOld = oldZ;
    }

    // Melee hits always arrive at the dragon itself (see ModClientEvents).
    // Here we check which part the player was looking at and apply its multiplier.
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        amount *= 1024.0F / 3000.0F;
        if (source.getDirectEntity() instanceof Player player) {
            UlyssanDragonPart part = this.getPartLookedAt(player);
            if (part != null) {
                amount *= part.getDamageMultiplier();
            }
        }
        if (this.getPhase() == PHASE_STUNNED) {
            amount *= 1.5F;                                       // lying on the ground = weak spot
        }
        // Arrows: ignore the short "invincible after a hit" time, otherwise they bounce off
        boolean arrowHit = source.getDirectEntity() instanceof AbstractArrow a && !(a instanceof ThrownTrident);
        if (arrowHit) {
            this.damageCooldownTime = 0;
        }
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && arrowHit) {
            this.stickArrow(level, (AbstractArrow) source.getDirectEntity());
        }
        if (!hurt || this.isDeadOrDying()) {
            return hurt;
        }

        int phase = this.getPhase();
        if (phase == PHASE_SLEEP) {
            this.wakeUp();                                        // attacked while sleeping
        } else if (this.isFlying() && phase == PHASE_NONE && this.fallCooldown <= 0
                && (amount >= 15.0F || this.random.nextInt(10) == 0)) {
            this.startFalling();                                  // knocked out of the sky
        } else if (!this.enraged && this.getHealth() < this.getMaxHealth() / 2) {
            this.enraged = true;                                  // roar once at half health
            this.triggerAnim("action", "enrage");
            this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 4.0F, 0.8F);
        } else if (phase == PHASE_NONE) {
            this.triggerAnim("action", amount >= 20.0F ? "hurt_heavy" : "hurt");
        }
        return hurt;
    }

    // Shoots an invisible ray from the player's eyes and returns the closest part it hits
    // (null = the body itself is closer, or no part was hit)
    private UlyssanDragonPart getPartLookedAt(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(8.0));
        double bestDistance = this.getBoundingBox().clip(eye, end)
                .map(eye::distanceToSqr).orElse(Double.MAX_VALUE);
        UlyssanDragonPart best = null;
        for (UlyssanDragonPart part : this.parts) {
            var hit = part.getBoundingBox().clip(eye, end);
            if (hit.isPresent() && eye.distanceToSqr(hit.get()) < bestDistance) {
                bestDistance = eye.distanceToSqr(hit.get());
                best = part;
            }
        }
        return best;
    }

    // Health, speed, damage ... (registered in RubyMod via EntityAttributeCreationEvent)
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()                                // Werte des Drachen
                .add(Attributes.MAX_HEALTH, 1024.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 50.0)
                .add(Attributes.FOLLOW_RANGE, 30.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 10.0)
                .add(Attributes.STEP_HEIGHT, 2.0)
                .add(Attributes.FLYING_SPEED, 0.5)
                .add(Attributes.FALL_DAMAGE_MULTIPLIER, 0.0);   // no fall damage

        /// Pay attention to the semicolon: It must now come after the last line.
    }

    // What the dragon does (lower number = higher priority)
    @Override
    protected void registerGoals() {                                                    // goalSelector determines what it does
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new DragonBusyGoal());
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));
        this.goalSelector.addGoal(4, new DragonFlyAroundGoal());
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8) {   // ← hier { statt );
            @Override
            public boolean canUse() {
                return !isFlying() && super.canUse();       // only walk around when on the ground
            }
        });                                                                             // ← hier erst });
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // Decides every frame which animation plays
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // 1) Movement: the "base" animation (walking, flying, sleeping, casting ...)
        controllers.add(new AnimationController<UlyssanDragonEntity>("movement", 5, test -> {
            UlyssanDragonEntity dragon = test.animatable();
            if (dragon.isDeadOrDying()) {
                return test.setAndContinue(switch (dragon.entityData.get(DEATH_TYPE)) {
                    case DEATH_IN_AIR -> DEATH_AIR;
                    case DEATH_FROZE -> DEATH_FROZEN;
                    case DEATH_SHATTERED -> DEATH_SHATTER;
                    default -> DEATH;
                });
            }
            switch (dragon.getPhase()) {
                case PHASE_INTRO:
                    return test.setAndContinue(SPAWN_INTRO);
                case PHASE_SLEEP:
                    return test.setAndContinue(switch (dragon.entityData.get(SLEEP_VARIANT)) {
                        case 1 -> SLEEP_TUCKED;
                        case 2 -> SLEEP_DOZE;
                        default -> SLEEP_CURLED;
                    });
                case PHASE_WAKING:
                    return test.setAndContinue(SLEEP_WAKE);
                case PHASE_FALLING:
                    return test.setAndContinue(dragon.getId() % 2 == 0 ? FALL_TUMBLE : FALL_SPIRAL);
                case PHASE_STUNNED:
                    return test.setAndContinue(FALL_IMPACT);
                case PHASE_CASTING:
                    Spell spell = dragon.getSpell();
                    if (!spell.overlay) {
                        return test.setAndContinue(spell.animation);
                    }
                    break;   // overlay spells: keep the normal flying animation underneath
                default:
                    break;
            }

            if (dragon.isFlying()) {
                double fallSpeed = dragon.yo - dragon.getY();         // how far it sank since the last tick
                if (fallSpeed > 0.3) {
                    return test.setAndContinue(FLY_DIVE);
                }
                if (!test.isMoving()) {
                    return test.setAndContinue(FLY_HOVER);
                }
                // How fast the body turns (degrees per tick) -> lean into the curve
                float turn = Mth.wrapDegrees(dragon.yBodyRot - dragon.yBodyRotO);
                if (turn > 4.0F) {
                    return test.setAndContinue(FLY_BANK_RIGHT);
                }
                if (turn < -4.0F) {
                    return test.setAndContinue(FLY_BANK_LEFT);
                }
                // Sinking slowly while moving -> spread the wings and glide instead of flapping
                if (fallSpeed > 0.05) {
                    return test.setAndContinue(FLY_GLIDE);
                }
                return test.setAndContinue(FLY_CRUISE);
            }

            if (!test.isMoving()) {
                float turn = Mth.wrapDegrees(dragon.yBodyRot - dragon.yBodyRotO);
                if (turn > 3.0F) {
                    return test.setAndContinue(TURN_RIGHT);
                }
                if (turn < -3.0F) {
                    return test.setAndContinue(TURN_LEFT);
                }
            }
            if (dragon.isAggressive()) {                       // has a target (set by MeleeAttackGoal)
                return test.setAndContinue(test.isMoving() ? RUN : IDLE_AGGRO);
            }
            if (dragon.entityData.get(ALERT)) {                // a player is near, but no fight yet
                return test.setAndContinue(test.isMoving() ? WALK_PROWL : IDLE_ALERT);
            }
            return test.setAndContinue(test.isMoving() ? WALK : IDLE);
        }));

        // 2) Actions: plays nothing by itself, only when the server triggers an animation
        controllers.add(new AnimationController<UlyssanDragonEntity>("action", 2, test -> PlayState.STOP)
                .triggerableAnim("bite", BITE)
                .triggerableAnim("claw", CLAW)
                .triggerableAnim("tail", TAIL)
                .triggerableAnim("bite_double", BITE_DOUBLE)
                .triggerableAnim("claw_right", CLAW_RIGHT)
                .triggerableAnim("claw_slam", CLAW_SLAM)
                .triggerableAnim("tail_slam", TAIL_SLAM)
                .triggerableAnim("stomp", STOMP)
                .triggerableAnim("wing_buffet", WING_BUFFET)
                .triggerableAnim("air_dive_bite", AIR_DIVE_BITE)
                .triggerableAnim("air_slash_left", AIR_SLASH_LEFT)
                .triggerableAnim("air_slash_right", AIR_SLASH_RIGHT)
                .triggerableAnim("ice_breath_air", Spell.ICE_BREATH_AIR.animation)
                .triggerableAnim("step_back", STEP_BACK)
                .triggerableAnim("hurt", HURT)
                .triggerableAnim("hurt_heavy", HURT_HEAVY)
                .triggerableAnim("enrage", ENRAGE)
                .triggerableAnim("takeoff", TAKEOFF)
                .triggerableAnim("land", LAND));
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        String[] attacks = this.isFlying() ? AIR_ATTACKS : GROUND_ATTACKS;
        this.triggerAnim("action", attacks[this.random.nextInt(attacks.length)]); // random attack
        return super.doHurtTarget(level, target);
    }

    // Remember how the dragon died, so the right death animation plays
    @Override
    public void die(DamageSource source) {
        int type = DEATH_GROUND;
        if (this.isFlying() || this.getPhase() == PHASE_FALLING) {
            type = DEATH_IN_AIR;
        } else if (source.is(DamageTypeTags.IS_FREEZING) || this.isFullyFrozen()) {
            type = DEATH_FROZE;
        } else if (source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE)) {
            type = DEATH_SHATTERED;
        }
        this.entityData.set(DEATH_TYPE, type);
        super.die(source);
    }

    // Wait until the death animation has played before the dragon disappears
    @Override
    protected void tickDeath() {
        this.deathTime++;
        int length = switch (this.entityData.get(DEATH_TYPE)) {
            case DEATH_IN_AIR -> 72;      // 3.6 s
            case DEATH_FROZE -> 56;       // 2.8 s
            case DEATH_SHATTERED -> 48;   // 2.4 s
            default -> 68;                // 3.4 s
        };
        if (this.deathTime >= length && !this.level().isClientSide() && !this.isRemoved()) {
            if (this.entityData.get(DEATH_TYPE) == DEATH_SHATTERED && this.level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.ITEM_SNOWBALL, this.getX(), this.getY() + 2, this.getZ(),
                        200, 3, 2, 3, 0.3);
                this.playSound(SoundEvents.GLASS_BREAK, 4.0F, 0.6F);
            }
            this.level().broadcastEntityEvent(this, (byte) 60);   // smoke particles
            this.remove(RemovalReason.KILLED);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FLYING, false);
        builder.define(PHASE, PHASE_NONE);
        builder.define(SPELL, 0);
        builder.define(SLEEP_VARIANT, 0);
        builder.define(DEATH_TYPE, DEATH_GROUND);
        builder.define(ALERT, false);
    }

    public boolean isFlying() {
        return this.entityData.get(FLYING);
    }

    private int getPhase() {
        return this.entityData.get(PHASE);
    }

    private void setPhase(int phase) {
        this.entityData.set(PHASE, phase);
        this.phaseTicks = 0;
    }

    private boolean isBusy() {
        return this.getPhase() != PHASE_NONE;
    }

    private Spell getSpell() {
        Spell[] spells = Spell.values();
        return spells[Mth.clamp(this.entityData.get(SPELL), 0, spells.length - 1)];
    }

    private void setFlying(boolean flying) {
        this.entityData.set(FLYING, flying);
        this.setNoGravity(flying);
        this.navigation.stop();
        this.moveControl = flying ? this.flyingMoveControl : this.groundMoveControl;
        this.navigation = flying ? this.flyingNavigation : this.groundNavigation;
        this.flightTicks = 0;
        this.resetFallDistance();
    }

    // Runs every tick on the server: decides what the dragon does next
    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        this.phaseTicks++;
        if (this.spellCooldown > 0) this.spellCooldown--;
        if (this.sleepCooldown > 0) this.sleepCooldown--;
        if (this.stepBackCooldown > 0) this.stepBackCooldown--;
        if (this.fallCooldown > 0) this.fallCooldown--;

        if (this.tickCount % 10 == 0) {
            this.entityData.set(ALERT, this.getTarget() == null && this.nearestPlayer(level, 24.0) != null);
        }

        switch (this.getPhase()) {
            case PHASE_INTRO -> {
                if (this.phaseTicks >= 80) this.setPhase(PHASE_NONE);              // 4 s
                return;
            }
            case PHASE_SLEEP -> {
                this.tickSleep(level);
                return;
            }
            case PHASE_WAKING -> {
                if (this.phaseTicks >= 70) {                                         // 3.5 s
                    this.setPhase(PHASE_NONE);
                    if (this.getTarget() != null) this.startSpell(Spell.ROAR);
                }
                return;
            }
            case PHASE_FALLING -> {
                if (this.onGround() || this.isInWater() || this.phaseTicks > 200) {
                    this.crashLanding(level);
                }
                return;
            }
            case PHASE_STUNNED -> {
                if (this.phaseTicks >= 106) this.setPhase(PHASE_NONE);             // impact 1.8 s + recover 3.5 s
                return;
            }
            case PHASE_CASTING -> {
                this.tickSpell(level);
                return;
            }
            default -> {
            }
        }

        LivingEntity target = this.getTarget();

        // A fight starts -> roar
        boolean hasTarget = target != null;
        if (hasTarget && !this.hadTarget && !this.isFlying() && this.onGround()) {
            this.hadTarget = true;
            this.startSpell(Spell.ROAR);
            return;
        }
        this.hadTarget = hasTarget;

        if (target != null) {
            double distance = this.distanceTo(target);
            // Too close -> jump back to get some room
            if (!this.isFlying() && distance < 3.5 && this.stepBackCooldown <= 0 && this.random.nextInt(30) == 0) {
                this.stepBackCooldown = 120;
                this.triggerAnim("action", "step_back");
                Vec3 away = this.position().subtract(target.position()).multiply(1, 0, 1).normalize();
                this.setDeltaMovement(this.getDeltaMovement().add(away.scale(1.2)).add(0, 0.3, 0));
            }
            // Cast a spell from time to time
            if (this.spellCooldown <= 0 && distance < 24 && this.random.nextInt(30) == 0) {
                Spell spell = this.chooseSpell(distance);
                if (spell != null) {
                    this.startSpell(spell);
                    return;
                }
            }
        } else if (!this.isFlying() && this.onGround() && this.sleepCooldown <= 0
                && this.random.nextInt(600) == 0 && this.nearestPlayer(level, 32.0) == null) {
            // Nobody around -> take a nap
            this.entityData.set(SLEEP_VARIANT, this.random.nextInt(3));
            this.setPhase(PHASE_SLEEP);
            return;
        }

        if (!this.isFlying()) {
            boolean targetFarAway = target != null && this.distanceToSqr(target) > 16 * 16;
            boolean targetHigh = target != null && target.getY() > this.getY() + 4;
            if (this.onGround() && (targetFarAway || targetHigh || this.random.nextInt(1200) == 0)) {
                this.setFlying(true);
                this.setDeltaMovement(this.getDeltaMovement().add(0, 0.6, 0));   // jump into the air
                this.triggerAnim("action", "takeoff");
            }
        } else {
            this.flightTicks++;
            // touched the ground again after a while -> land
            if (this.onGround() && this.flightTicks > 40) {
                this.setFlying(false);
                this.triggerAnim("action", "land");
            }
        }
    }

    // ---------- Sleeping ----------

    private void tickSleep(ServerLevel level) {
        this.setTarget(null);                                     // sleeping dragons don't hunt
        if (this.phaseTicks % 20 == 0) {
            this.heal(2.0F);                                      // a nap heals a little
        }
        if (this.phaseTicks > 84 && this.nearestPlayer(level, 10.0) != null) {
            this.wakeUp();                                        // someone sneaks too close
        }
    }

    private void wakeUp() {
        this.setPhase(PHASE_WAKING);
        this.sleepCooldown = 2400;
        this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 3.0F, 1.2F);
    }

    // ---------- Falling out of the sky ----------

    private void startFalling() {
        this.setFlying(false);                                    // gravity is back
        this.setPhase(PHASE_FALLING);
        this.fallCooldown = 600;
        this.setDeltaMovement(this.getDeltaMovement().multiply(0.3, 0, 0.3).add(0, -0.4, 0));
        this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 4.0F, 0.6F);
    }

    private void crashLanding(ServerLevel level) {
        this.setPhase(PHASE_STUNNED);
        this.playSound(SoundEvents.GENERIC_EXPLODE.value(), 3.0F, 0.7F);
        level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 0.5, this.getZ(), 60, 3, 0.3, 3, 0.1);
        // Everything below the dragon gets hit
        for (LivingEntity entity : this.enemiesAround(level, this.position(), 5.0)) {
            entity.hurtServer(level, this.damageSources().mobAttack(this), 12.0F);
        }
    }

    // ---------- Spells ----------

    private @Nullable Spell chooseSpell(double distance) {
        if (this.isFlying()) {
            return this.random.nextBoolean() ? Spell.ICE_BREATH_AIR : Spell.WIND_CONTROL;
        }
        if (this.getHealth() < this.getMaxHealth() * 0.6F && !this.hasEffect(MobEffects.RESISTANCE)
                && this.random.nextInt(3) == 0) {
            return Spell.ICE_ARMOR;
        }
        if (distance < 6) {
            Spell[] close = {Spell.FREEZING, Spell.FROST_HALO, Spell.WIND_CONTROL, Spell.ICE_BREATH_SWEEP};
            return close[this.random.nextInt(close.length)];
        }
        Spell[] far = {Spell.ICE_BREATH, Spell.ICE_BREATH_SWEEP, Spell.ICE_BEAM, Spell.SNOWSTORM, Spell.FREEZING};
        return far[this.random.nextInt(far.length)];
    }

    private void startSpell(Spell spell) {
        this.entityData.set(SPELL, spell.ordinal());
        this.setPhase(PHASE_CASTING);
        this.castYaw = this.yBodyRot;
        this.beamTarget = null;
        if (spell.overlay) {
            this.triggerAnim("action", "ice_breath_air");
        }
    }

    private void tickSpell(ServerLevel level) {
        Spell spell = this.getSpell();
        int t = this.phaseTicks;
        LivingEntity target = this.getTarget();

        switch (spell) {
            case ROAR -> {
                if (t == 12) {
                    this.playSound(SoundEvents.ENDER_DRAGON_GROWL, 5.0F, 0.7F);
                    for (LivingEntity e : this.enemiesAround(level, this.position(), 16.0)) {
                        e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 0), this);
                    }
                }
            }
            case ICE_BREATH, ICE_BREATH_AIR -> {
                if (t >= 20 && t <= 56 && t % 2 == 0) {
                    Vec3 dir = target != null
                            ? target.getEyePosition().subtract(this.mouthPosition()).normalize()
                            : Vec3.directionFromRotation(0, this.yBodyRot);
                    this.breathe(level, dir, spell == Spell.ICE_BREATH_AIR ? 16.0 : 12.0);
                }
            }
            case ICE_BREATH_SWEEP -> {
                if (t >= 20 && t <= 56 && t % 2 == 0) {
                    float sweep = Mth.lerp((t - 20) / 36.0F, -60.0F, 60.0F);     // from left to right
                    this.setYBodyRot(this.castYaw + sweep);
                    this.setYHeadRot(this.castYaw + sweep);
                    this.breathe(level, Vec3.directionFromRotation(15.0F, this.castYaw + sweep), 12.0);
                }
            }
            case ICE_BEAM -> {
                if (t == 10 && target != null) {
                    this.beamTarget = target.position();
                }
                if (this.beamTarget != null && t > 10 && t < 34 && t % 3 == 0) {
                    // warning circle on the ground
                    level.sendParticles(ParticleTypes.SNOWFLAKE, this.beamTarget.x, this.beamTarget.y + 0.2,
                            this.beamTarget.z, 20, 1.5, 0.05, 1.5, 0.0);
                }
                if (this.beamTarget != null && t == 34) {
                    for (int y = 0; y < 20; y++) {
                        level.sendParticles(ParticleTypes.SNOWFLAKE, this.beamTarget.x, this.beamTarget.y + y,
                                this.beamTarget.z, 8, 0.6, 0.5, 0.6, 0.02);
                    }
                    this.playSound(SoundEvents.GLASS_BREAK, 3.0F, 0.5F);
                    for (LivingEntity e : this.enemiesAround(level, this.beamTarget, 2.5)) {
                        e.hurtServer(level, this.damageSources().indirectMagic(this, this), 20.0F);
                        this.freeze(e, 200);
                    }
                }
            }
            case FREEZING -> {
                if (t == 30) {
                    this.playSound(SoundEvents.POWDER_SNOW_BREAK, 4.0F, 0.5F);
                    this.ring(level, ParticleTypes.SNOWFLAKE, 10.0);
                    for (LivingEntity e : this.enemiesAround(level, this.position(), 10.0)) {
                        e.hurtServer(level, this.damageSources().indirectMagic(this, this), 8.0F);
                        this.freeze(e, 240);
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 2), this);
                    }
                }
            }
            case FROST_HALO -> {
                if (t == 28) {
                    this.playSound(SoundEvents.GLASS_BREAK, 4.0F, 0.8F);
                    this.ring(level, ParticleTypes.ITEM_SNOWBALL, 9.0);
                    for (LivingEntity e : this.enemiesAround(level, this.position(), 9.0)) {
                        e.hurtServer(level, this.damageSources().indirectMagic(this, this), 10.0F);
                        this.pushAway(e, 1.6, 0.5);
                    }
                }
            }
            case ICE_ARMOR -> {
                if (t == 20) {
                    this.playSound(SoundEvents.POWDER_SNOW_PLACE, 4.0F, 0.6F);
                    level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 2, this.getZ(),
                            120, 2.5, 2, 2.5, 0.02);
                    this.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 300, 1));
                    this.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 300, 4));
                }
            }
            case SNOWSTORM -> {
                if (t >= 20 && t % 4 == 0) {
                    level.sendParticles(ParticleTypes.SNOWFLAKE, this.getX(), this.getY() + 6, this.getZ(),
                            80, 14, 4, 14, 0.05);
                }
                if (t >= 20 && t % 10 == 0) {
                    for (LivingEntity e : this.enemiesAround(level, this.position(), 20.0)) {
                        e.hurtServer(level, this.damageSources().indirectMagic(this, this), 2.0F);
                        this.freeze(e, 80);
                        e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 0), this);
                        e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0), this);
                    }
                }
            }
            case WIND_CONTROL -> {
                if (t == 16) {
                    this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 5.0F, 0.6F);
                    this.ring(level, ParticleTypes.CLOUD, 12.0);
                    for (LivingEntity e : this.enemiesAround(level, this.position(), 12.0)) {
                        this.pushAway(e, 2.5, 0.8);
                    }
                }
            }
        }

        if (t >= spell.ticks) {
            this.setPhase(PHASE_NONE);
            this.spellCooldown = 100 + this.random.nextInt(80);
        }
    }

    // Cone of ice in front of the mouth
    private void breathe(ServerLevel level, Vec3 dir, double length) {
        Vec3 mouth = this.mouthPosition();
        for (double d = 1.0; d < length; d += 1.0) {
            Vec3 p = mouth.add(dir.scale(d));
            double spread = d * 0.15;
            level.sendParticles(ParticleTypes.SNOWFLAKE, p.x, p.y, p.z, 3, spread, spread, spread, 0.02);
        }
        if (this.phaseTicks % 8 == 0) {
            this.playSound(SoundEvents.POWDER_SNOW_FALL, 3.0F, 0.6F);
        }
        for (LivingEntity e : this.enemiesAround(level, mouth, length)) {
            Vec3 toTarget = e.getBoundingBox().getCenter().subtract(mouth);
            if (toTarget.normalize().dot(dir) > 0.82) {                        // inside a ~35° cone
                e.hurtServer(level, this.damageSources().indirectMagic(this, this), 3.0F);
                this.freeze(e, 60);
                e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), this);
            }
        }
    }

    private Vec3 mouthPosition() {
        return this.head.position().add(0, 1.0, 0);
    }

    private void freeze(LivingEntity entity, int ticks) {
        int max = entity.getTicksRequiredToFreeze() + 200;
        entity.setTicksFrozen(Math.min(max, entity.getTicksFrozen() + ticks));
    }

    private void pushAway(LivingEntity entity, double strength, double up) {
        Vec3 away = entity.position().subtract(this.position()).multiply(1, 0, 1).normalize();
        entity.setDeltaMovement(entity.getDeltaMovement().add(away.x * strength, up, away.z * strength));
        entity.needsSync = true;                                  // tell players about the new speed
    }

    private void ring(ServerLevel level, ParticleOptions particle, double radius) {
        for (int i = 0; i < 48; i++) {
            double angle = i * Math.PI * 2 / 48;
            level.sendParticles(particle, this.getX() + Math.cos(angle) * radius, this.getY() + 0.5,
                    this.getZ() + Math.sin(angle) * radius, 3, 0.2, 0.2, 0.2, 0.02);
        }
    }

    private List<LivingEntity> enemiesAround(ServerLevel level, Vec3 center, double radius) {
        AABB box = new AABB(center, center).inflate(radius);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e != this
                && e.isAlive()
                && !(e instanceof UlyssanDragonEntity)
                && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(e)
                && e.position().distanceToSqr(center) <= radius * radius);
    }

    private @Nullable Player nearestPlayer(ServerLevel level, double radius) {
        Player best = null;
        double bestDistance = radius * radius;
        for (Player player : level.players()) {
            double distance = player.distanceToSqr(this);
            if (distance < bestDistance && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(player)) {
                best = player;
                bestDistance = distance;
            }
        }
        return best;
    }

    // How strongly the dragon accelerates in the air (Minecraft's default for mobs is only 0.02)
    @Override
    protected float getFlyingSpeed() {
        return this.isFlying() ? this.getSpeed() * 0.1F : super.getFlyingSpeed();
    }

    // Remember in the save file if the dragon was flying / sleeping
    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Flying", this.isFlying());
        output.putBoolean("Enraged", this.enraged);
        output.putBoolean("Sleeping", this.getPhase() == PHASE_SLEEP);
        output.putInt("SleepVariant", this.entityData.get(SLEEP_VARIANT));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.setFlying(input.getBooleanOr("Flying", false));
        this.enraged = input.getBooleanOr("Enraged", false);
        this.entityData.set(SLEEP_VARIANT, input.getIntOr("SleepVariant", 0));
        this.setPhase(input.getBooleanOr("Sleeping", false) ? PHASE_SLEEP : PHASE_NONE);
    }

    // ---------- Stuck arrows ----------

    // The real arrow gets removed by Minecraft after the hit, so we put a copy where it hit
    private void stickArrow(ServerLevel level, AbstractArrow arrow) {
        Vec3 start = arrow.position();
        Vec3 motion = arrow.getDeltaMovement();
        Vec3 dir = motion.lengthSqr() > 1.0E-6 ? motion.normalize() : Vec3.ZERO;
        Vec3 end = start.add(dir.scale(6.0));

        // Find the point where the arrow enters the body or one of the extra hitboxes
        Vec3 hit = null;
        double best = Double.MAX_VALUE;
        AABB[] boxes = new AABB[this.parts.length + 1];
        boxes[0] = this.getBoundingBox();
        for (int i = 0; i < this.parts.length; i++) {
            boxes[i + 1] = this.parts[i].getBoundingBox();
        }
        for (AABB box : boxes) {
            var clip = box.clip(start, end);
            if (clip.isPresent() && start.distanceToSqr(clip.get()) < best) {
                best = start.distanceToSqr(clip.get());
                hit = clip.get();
            }
        }
        if (hit == null) {
            hit = start;
        }
        Vec3 pos = hit.add(dir.scale(0.35));   // push the tip a little bit into the scales

        if (!(arrow.getType().create(level, EntitySpawnReason.TRIGGERED) instanceof AbstractArrow stuck)) {
            return;
        }
        stuck.snapTo(pos.x, pos.y, pos.z, arrow.getYRot(), arrow.getXRot());
        stuck.setNoPhysics(true);
        stuck.setNoGravity(true);
        stuck.setCritArrow(false);
        stuck.setSilent(true);
        stuck.pickup = AbstractArrow.Pickup.DISALLOWED;     // can't be collected (no free arrows)

        // Too many arrows -> the oldest one falls out
        List<Entity> passengers = this.getPassengers();
        if (passengers.size() >= MAX_STUCK_ARROWS) {
            passengers.getFirst().discard();
        }
        level.addFreshEntity(stuck);
        stuck.startRiding(this, true, false);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof AbstractArrow && this.getPassengers().size() < MAX_STUCK_ARROWS;
    }

    // Runs on server AND client when an arrow starts "riding": remember where it sits on the body
    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        Vec3 offset = passenger.position().subtract(this.position());
        double yaw = Math.toRadians(this.yBodyRot);
        double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
        float forward = (float) (offset.x * forwardX + offset.z * forwardZ);
        float side = (float) (offset.x * forwardZ - offset.z * forwardX);
        this.stuckArrows.put(passenger, new float[]{forward, side, (float) offset.y,
                passenger.getYRot() - this.yBodyRot, passenger.getXRot()});
    }

    @Override
    protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        this.stuckArrows.remove(passenger);
    }

    // Every tick: move each arrow along with the dragon (and turn it with the body)
    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        float[] o = this.stuckArrows.get(passenger);
        if (o == null) {
            super.positionRider(passenger, moveFunction);
            return;
        }
        double yaw = Math.toRadians(this.yBodyRot);
        double forwardX = -Math.sin(yaw), forwardZ = Math.cos(yaw);
        moveFunction.accept(passenger,
                this.getX() + forwardX * o[0] + forwardZ * o[1],
                this.getY() + o[2],
                this.getZ() + forwardZ * o[0] - forwardX * o[1]);
        passenger.setYRot(this.yBodyRot + o[3]);
        passenger.setXRot(o[4]);
    }

    // Dragon dies or gets removed -> its arrows disappear too (instead of floating in the air)
    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide() && reason.shouldDestroy()) {
            for (Entity passenger : List.copyOf(this.getPassengers())) {
                passenger.discard();
            }
        }
        super.remove(reason);
    }

    // An ice dragon doesn't freeze (frozen mobs shake when they are rendered)
    @Override
    public void setTicksFrozen(int ticks) {
        super.setTicksFrozen(0);
    }

    // A boss should never disappear just because the player is far away
    @Override
    public boolean removeWhenFarAway(double distanceSquared) {
        return false;
    }

    // Player comes close enough to see the dragon -> show the boss bar
    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.bossEvent.addPlayer(player);
    }

    // Player is too far away -> hide the boss bar
    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }


    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return this.cache;                                                                  // Save the animation state
    }
}
