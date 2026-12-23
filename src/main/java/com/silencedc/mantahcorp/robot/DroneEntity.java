package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/** The containment drone. Four of them surround an escaped dinosaur; see {@link FormationGoal}. */
public class DroneEntity extends SecurityRobot {
    /** Blocks per tick. */
    public static final double CRUISE = 0.25;
    public static final double FAST = 0.5;

    private static final double HOVER_HEIGHT = 2;
    private static final double WORKING_HEIGHT = 3;
    /** Minecraft gives up on detours well before this distance, and flying around a building is a long one. */
    private static final double SEARCH_RANGE = 128;
    private static final double SINK_SPEED = 0.12;

    private static final RawAnimation HOVER = RawAnimation.begin().thenLoop("hover");
    private static final RawAnimation BARRIER = RawAnimation.begin().thenLoop("barrier");
    private static final RawAnimation LANDED = RawAnimation.begin().thenLoop("landed");
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

    /** The entity id of the drone at the other end of this one's barrier, or 0. */
    private static final EntityDataAccessor<Integer> LINK = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
    /** How far the barrier hangs down. */
    private static final EntityDataAccessor<Float> DROP = SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.FLOAT);

    /** Shared with the other drones of a formation: whether it holds its place, or is busy with gas. */
    boolean inPlace;
    boolean spraying;
    /** Client only. */
    private Vec3 shownVelocity = Vec3.ZERO;

    public DroneEntity(EntityType<? extends DroneEntity> type, Level level) {
        super(type, level);
        moveControl = new DroneMoveControl(this);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(CRUISE).add(Attributes.FOLLOW_RANGE, SEARCH_RANGE).add(Attributes.MAX_HEALTH, 24).add(Attributes.ARMOR, 6);
    }

    @Override
    public UnitType unitType() {
        return UnitType.DRONE;
    }

    @Override
    protected double walkPace() {
        return CRUISE;
    }

    @Override
    protected double runPace() {
        return FAST;
    }

    @Override
    public double runFactor() {
        return FAST / CRUISE;
    }

    @Override
    protected Goal missionGoal() {
        return new FormationGoal(this);
    }

    // --- Flight ---

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        return navigation;
    }

    @Override
    Travel wayOfMoving() {
        return new FlightTravel(this);
    }

    /** Its whole body points where {@link DroneMoveControl} turns it. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    void watch(Vec3 place) {
        ((DroneMoveControl) moveControl).watch(place);
    }

    /** Above the head of whoever stands there, or lower under a low ceiling. */
    @Override
    Vec3 workingPlace(Vec3 ground) {
        return above(ground, WORKING_HEIGHT);
    }

    @Override
    BlockPos postAt(BlockPos ground) {
        return ground.above((int) HOVER_HEIGHT);
    }

    @Override
    BlockPos postHere() {
        Vec3 floor = level().clip(new ClipContext(position().add(0, 0.1, 0), position().subtract(0, HOVER_HEIGHT, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this)).getLocation();
        return position().y - floor.y >= HOVER_HEIGHT - 0.1 ? blockPosition() : BlockPos.containing(above(floor, HOVER_HEIGHT));
    }

    @Override
    double postSlack() {
        return 1.2;
    }

    @Override
    double dockingHeight() {
        return 1.2;
    }

    private Vec3 above(Vec3 ground, double height) {
        Vec3 from = ground.add(0, 0.1, 0);
        var up = level().clip(new ClipContext(from, from.add(0, height + getBbHeight(), 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double room = up.getType() == HitResult.Type.MISS ? height : up.getLocation().y - ground.y - getBbHeight() - 0.1;
        return ground.add(0, Math.max(0, Math.min(height, room)), 0);
    }

    /** True while the rotors carry it. */
    public boolean isAirborne() {
        return stance() == RobotStance.STANDING || stance() != RobotStance.CHARGING && !onGround();
    }

    /** {@link DroneMoveControl} sets the speed. Gravity and drag have no part in it. */
    @Override
    public void travel(Vec3 input) {
        if (!isControlledByLocalInstance()) {
            return;
        }
        if (stance() == RobotStance.CHARGING) {
            setDeltaMovement(Vec3.ZERO);
        } else if (stance() != RobotStance.STANDING) {
            // Standing by, or out of power: it settles gently on whatever is below.
            setDeltaMovement(getDeltaMovement().lerp(new Vec3(0, -SINK_SPEED, 0), 0.15));
        }
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {}

    @Override
    public boolean onClimbable() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            shownVelocity = shownVelocity.lerp(new Vec3(getX() - xo, getY() - yo, getZ() - zo), 0.25);
        }
    }

    /** Client only: smoothed, for leaning into the flight. */
    public Vec3 shownVelocity() {
        return shownVelocity;
    }

    // --- Barrier ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LINK, 0);
        builder.define(DROP, 0F);
    }

    /** Raises an energy barrier between this drone and another. */
    public void linkTo(DroneEntity other, float drop) {
        if (entityData.get(LINK) == 0) {
            playSound(SoundEvents.BEACON_ACTIVATE, 0.6F, 1.6F);
        }
        entityData.set(LINK, other.getId());
        entityData.set(DROP, drop);
    }

    public void unlink() {
        if (entityData.get(LINK) != 0) {
            entityData.set(LINK, 0);
            playSound(SoundEvents.BEACON_DEACTIVATE, 0.6F, 1.6F);
        }
    }

    public boolean hasBarrier() {
        return entityData.get(LINK) != 0;
    }

    @Nullable
    public Entity linked() {
        return hasBarrier() ? level().getEntity(entityData.get(LINK)) : null;
    }

    public float barrierDrop() {
        return entityData.get(DROP);
    }

    /** The barrier is drawn with the drone, so it must not vanish when only the drone leaves the view. */
    @Override
    public AABB getBoundingBoxForCulling() {
        Entity other = linked();
        AABB box = super.getBoundingBoxForCulling();
        return other == null ? box : box.minmax(other.getBoundingBox()).expandTowards(0, -barrierDrop(), 0);
    }

    // --- Sound, from the base game until the original sounds are made ---

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return isAirborne() ? SoundEvents.BEACON_AMBIENT : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 60;
    }

    @Override
    protected float getSoundVolume() {
        return 0.35F;
    }

    @Override
    public float getVoicePitch() {
        return 1.9F;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.COPPER_HIT;
    }

    // --- Animation ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 10,
                state -> state.setAndContinue(!isAirborne() ? LANDED : hasBarrier() ? BARRIER : HOVER)));
        controllers.add(new AnimationController<>(this, "rotors", 0,
                state -> isAirborne() ? state.setAndContinue(SPIN) : PlayState.STOP));
    }
}
