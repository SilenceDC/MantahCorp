package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.security.ReleaseReason;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/** The normal B.R.A.D.: a quadruped that will patrol, track and report. */
public class BradEntity extends PathfinderMob implements GeoEntity, SecurityUnit {
    /**
     * Ground speeds in blocks per tick at which the feet do not slide, printed by tools/models/brad.py.
     * An in-game test measures that the robot really moves this fast.
     */
    public static final double WALK_PACE = 0.0792;
    public static final double RUN_PACE = 0.2431;
    /** Attribute value and run factor that produce those paces on ordinary ground. */
    static final double WALK_SPEED = attributeFor(WALK_PACE);
    public static final double RUN_FACTOR = attributeFor(RUN_PACE) / WALK_SPEED;

    private static final double RUN_ANIMATION_FROM = (WALK_PACE + RUN_PACE) / 2;
    private static final double ALERT_RANGE = 32;

    private static final EntityDataAccessor<Byte> STANCE = SynchedEntityData.defineId(BradEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> ALERT = SynchedEntityData.defineId(BradEntity.class, EntityDataSerializers.BOOLEAN);

    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation WALK = RawAnimation.begin().thenLoop("walk");
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop("run");
    private static final RawAnimation TURN = RawAnimation.begin().thenLoop("turn");
    private static final RawAnimation SIT = RawAnimation.begin().thenLoop("sit");
    private static final RawAnimation CHARGE = RawAnimation.begin().thenLoop("charge");
    private static final RawAnimation JAW_OPEN = RawAnimation.begin().thenLoop("alert");

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private float battery = 1;
    @Nullable
    private UUID leader;
    private boolean connected;
    /** Client only: smoothed, because positions arrive unevenly over the network. */
    private double shownPace;
    private float shownTurn;

    public BradEntity(EntityType<? extends BradEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ARMOR, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5)
                .add(Attributes.STEP_HEIGHT, 1)
                .add(Attributes.FOLLOW_RANGE, 48)
                .add(Attributes.MOVEMENT_SPEED, WALK_SPEED);
    }

    /**
     * Minecraft applies a mob's speed twice (as input and as strength), then ground friction leaves
     * 0.6 x 0.91 of it each tick. Solving for the steady state gives the attribute for a pace.
     */
    private static double attributeFor(double pace) {
        return Math.sqrt(pace * (1 - 0.6 * 0.91) / 0.98);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new HoldStanceGoal(this));
        goalSelector.addGoal(2, new FollowLeaderGoal(this));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STANCE, (byte) 0);
        builder.define(ALERT, false);
    }

    // --- State ---

    public RobotStance stance() {
        return RobotStance.VALUES[entityData.get(STANCE)];
    }

    public void setStance(RobotStance stance) {
        entityData.set(STANCE, (byte) stance.ordinal());
    }

    /** True while an escaped dinosaur is near. Shown by red eyes and an open jaw. */
    public boolean isAlert() {
        return entityData.get(ALERT);
    }

    public void setAlert(boolean alert) {
        entityData.set(ALERT, alert);
    }

    @Nullable
    public Player leader() {
        return leader == null ? null : level().getPlayerByUUID(leader);
    }

    public void follow(@Nullable Player player) {
        leader = player == null ? null : player.getUUID();
        if (player != null) {
            setStance(RobotStance.STANDING);
        }
    }

    // --- Life in the world ---

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            shownPace = Mth.lerp(0.4, shownPace, Math.hypot(getX() - xo, getZ() - zo));
            shownTurn = Mth.lerp(0.4F, shownTurn, Math.abs(Mth.wrapDegrees(yBodyRot - yBodyRotO)));
        } else if (!connected && !isRemoved()) {
            // Robots can load before the facility has started, so this is retried until it works.
            FacilityEvents.running().ifPresent(facility -> {
                connected = true;
                setCustomName(Component.literal(facility.connect(this).name()));
            });
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if ((tickCount + getId()) % 20 == 0) {
            FacilityEvents.running().ifPresent(this::updateFromFacility);
        }
    }

    private void updateFromFacility(Facility facility) {
        FacilityPos here = unitPosition();
        setAlert(facility.security().incidents().stream()
                .anyMatch(incident -> here.distanceSquared(incident.position()) < ALERT_RANGE * ALERT_RANGE));
        // Name tags rename the unit everywhere, including on the tablet.
        UnitRecord record = facility.data().unit(getUUID());
        if (record != null && getCustomName() != null && !record.name().equals(getCustomName().getString())) {
            facility.renameUnit(getUUID(), getCustomName().getString());
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (connected) {
            connected = false;
            boolean destroyed = getRemovalReason() != null && getRemovalReason().shouldDestroy();
            FacilityEvents.running().ifPresent(facility -> facility.disconnect(this, destroyed));
        }
    }

    /** Use: follow me, or stay here. Sneak and use: sit, or stand up. */
    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand).is(Items.NAME_TAG)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND) {
            if (!FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                player.displayClientMessage(Component.translatable("message.mantahcorp.unit.denied", getDisplayName()), true);
                return InteractionResult.CONSUME;
            }
            String message;
            if (player.isSecondaryUseActive()) {
                boolean sit = stance() != RobotStance.SITTING;
                follow(null);
                setStance(sit ? RobotStance.SITTING : RobotStance.STANDING);
                message = sit ? "sit" : "stand";
            } else {
                boolean follow = !player.getUUID().equals(leader);
                follow(follow ? player : null);
                message = follow ? "follow" : "stay";
            }
            player.displayClientMessage(Component.translatable("message.mantahcorp.unit." + message, getDisplayName()), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Battery", battery);
        tag.putString("Stance", stance().name());
        if (leader != null) {
            tag.putUUID("Leader", leader);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("Battery")) {
            battery = Mth.clamp(tag.getFloat("Battery"), 0, 1);
        }
        for (RobotStance stance : RobotStance.VALUES) {
            if (stance.name().equals(tag.getString("Stance"))) {
                setStance(stance);
            }
        }
        leader = tag.hasUUID("Leader") ? tag.getUUID("Leader") : null;
    }

    // Stand-ins from the base game until the original sounds are made.

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.15F, 1.6F);
    }

    /** The head and tail reach past the hitbox and must not vanish at the edge of the view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(1);
    }

    // --- Security network ---

    @Override
    public UUID unitId() {
        return getUUID();
    }

    @Override
    public UnitType unitType() {
        return UnitType.BRAD;
    }

    @Override
    public FacilityPos unitPosition() {
        return new FacilityPos(level().dimension().location().toString(), getX(), getY(), getZ());
    }

    @Override
    public float batteryLevel() {
        return battery;
    }

    /** Not yet: it has no tracking behavior, so the network must not count on it. */
    @Override
    public boolean isOperational() {
        return false;
    }

    @Override
    public void onAssigned(Incident incident) {}

    @Override
    public void onReleased(Incident incident, ReleaseReason reason) {}

    // --- Animation ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 5, state -> state.setAndContinue(bodyAnimation())));
        controllers.add(new AnimationController<>(this, "jaw", 4,
                state -> isAlert() ? state.setAndContinue(JAW_OPEN) : PlayState.STOP));
    }

    private RawAnimation bodyAnimation() {
        if (shownPace > RUN_ANIMATION_FROM) {
            return RUN;
        }
        if (shownPace > WALK_PACE * 0.25) {
            return WALK;
        }
        return switch (stance()) {
            case SITTING -> SIT;
            case CHARGING -> CHARGE;
            case STANDING -> shownTurn > 1.5F ? TURN : IDLE;
        };
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }
}
