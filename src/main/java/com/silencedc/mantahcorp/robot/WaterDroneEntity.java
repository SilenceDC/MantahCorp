package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/** Swims. It patrols lakes, and leads escaped dinosaurs back that never come on land; see {@link HerdGoal}. */
public class WaterDroneEntity extends SecurityRobot {
    /** Blocks per tick. */
    public static final double CRUISE = 0.18;
    public static final double FAST = 0.46;

    private static final double ABOVE_GROUND = 1.6;
    private static final RawAnimation HOVER = RawAnimation.begin().thenLoop("hover");
    private static final RawAnimation SWIM = RawAnimation.begin().thenLoop("swim");
    private static final RawAnimation BARRIER = RawAnimation.begin().thenLoop("barrier");
    private static final RawAnimation LANDED = RawAnimation.begin().thenLoop("landed");
    private static final RawAnimation SPIN = RawAnimation.begin().thenLoop("spin");

    /** The entity id of the drone at the other end of its energy wall, or 0. */
    private static final EntityDataAccessor<Integer> LINK = SynchedEntityData.defineId(WaterDroneEntity.class, EntityDataSerializers.INT);

    /** Client only. */
    private Vec3 shownVelocity = Vec3.ZERO;

    public WaterDroneEntity(EntityType<? extends WaterDroneEntity> type, Level level) {
        super(type, level);
        moveControl = new Swimming(this);
        setPathfindingMalus(PathType.WATER, 0);
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(CRUISE).add(Attributes.FOLLOW_RANGE, 64).add(Attributes.MAX_HEALTH, 26).add(Attributes.ARMOR, 6);
    }

    @Override
    public UnitType unitType() {
        return UnitType.WATER_DRONE;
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
    double factorFor(double pace) {
        return pace / CRUISE;
    }

    @Override
    protected Goal missionGoal() {
        return new HerdGoal(this);
    }

    /** Without everything that has to do with land. */
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new PowerOffGoal(this));
        goalSelector.addGoal(2, missionGoal());
        goalSelector.addGoal(3, new ChargeGoal(this));
        goalSelector.addGoal(4, new StandbyGoal(this));
        goalSelector.addGoal(4, new FollowLeaderGoal(this));
        goalSelector.addGoal(4, new PatrolGoal(this));
        goalSelector.addGoal(4, new SwimRoundsGoal(this));
        goalSelector.addGoal(4, new KeepPostGoal(this));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
    }

    @Override
    Travel newTravel() {
        return new SwimTravel(this);
    }

    @Override
    Travel wayOfMoving() {
        return new SwimTravel(this);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new WaterBoundPathNavigation(this, level);
    }

    @Override
    Vec3 workingPlace(Vec3 ground) {
        return SwimTravel.inWater(level(), ground, ABOVE_GROUND);
    }

    @Override
    BlockPos postAt(BlockPos ground) {
        return BlockPos.containing(workingPlace(Vec3.atBottomCenterOf(ground)));
    }

    @Override
    double postSlack() {
        return 1.5;
    }

    @Override
    double dockingHeight() {
        return 1.1;
    }

    // --- Swimming ---

    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
                yBodyRot = getYRot();
            }
        };
    }

    @Override
    public void travel(Vec3 input) {
        if (!isControlledByLocalInstance()) {
            return;
        }
        if (stance() == RobotStance.CHARGING) {
            setDeltaMovement(Vec3.ZERO);
        } else if (!isInWater()) {
            // On land it falls, and can only push itself a little.
            Vec3 now = getDeltaMovement();
            setDeltaMovement(Mth.clamp(now.x * 0.8, -0.08, 0.08), now.y - 0.08, Mth.clamp(now.z * 0.8, -0.08, 0.08));
        } else if (stance() != RobotStance.STANDING) {
            setDeltaMovement(getDeltaMovement().lerp(new Vec3(0, -0.05, 0), 0.15));
        } else if (getDeltaMovement().y > 0 && !SwimTravel.isWater(level(), position().add(0, getBbHeight() + 0.1, 0))) {
            setDeltaMovement(getDeltaMovement().multiply(1, 0, 1)); // It stays below the surface.
        }
        move(MoverType.SELF, getDeltaMovement());
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            shownVelocity = shownVelocity.lerp(new Vec3(getX() - xo, getY() - yo, getZ() - zo), 0.2);
        }
    }

    /** Client only: smoothed, for leaning into the turn. */
    public Vec3 shownVelocity() {
        return shownVelocity;
    }

    private static final class Swimming extends MoveControl {
        private static final double RESPONSE = 0.14;
        private static final float TURN = 8;

        Swimming(WaterDroneEntity drone) {
            super(drone);
        }

        @Override
        public void tick() {
            WaterDroneEntity drone = (WaterDroneEntity) mob;
            Vec3 wanted = Vec3.ZERO;
            if (operation == Operation.MOVE_TO) {
                operation = Operation.WAIT;
                Vec3 way = new Vec3(wantedX, wantedY, wantedZ).subtract(drone.position());
                double top = CRUISE * speedModifier * drone.vigor();
                wanted = way.normalize().scale(drone.getNavigation().isDone() ? Math.min(top, way.length() * 0.12) : Math.min(top, 0.26));
            }
            Vec3 now = drone.getDeltaMovement().lerp(wanted, RESPONSE);
            drone.setDeltaMovement(now);
            if (now.horizontalDistance() > 0.03) {
                float yaw = (float) (Mth.atan2(now.z, now.x) * Mth.RAD_TO_DEG) - 90;
                drone.setYRot(Mth.approachDegrees(drone.getYRot(), yaw, TURN));
            }
        }
    }

    // --- The energy wall ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LINK, 0);
    }

    void linkTo(WaterDroneEntity other) {
        if (entityData.get(LINK) == 0) {
            playSound(ModSounds.BARRIER_ON.get(), 0.8F, 0.8F);
        }
        entityData.set(LINK, other.getId());
    }

    void unlink() {
        if (entityData.get(LINK) != 0) {
            entityData.set(LINK, 0);
            playSound(ModSounds.BARRIER_OFF.get(), 0.8F, 0.8F);
        }
    }

    public boolean hasBarrier() {
        return entityData.get(LINK) != 0;
    }

    @Nullable
    public Entity linked() {
        return hasBarrier() ? level().getEntity(entityData.get(LINK)) : null;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        AABB box = super.getBoundingBoxForCulling();
        Entity other = linked();
        return other == null ? box : box.minmax(other.getBoundingBox()).inflate(3);
    }

    @Override
    protected boolean growls() {
        return false;
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "body", 10, state -> state.setAndContinue(stance() != RobotStance.STANDING ? LANDED
                : hasBarrier() ? BARRIER : shownPace() > CRUISE * 0.3 ? SWIM : HOVER)));
        controllers.add(new AnimationController<>(this, "propellers", 0,
                state -> stance() == RobotStance.STANDING && shownPace() > 0.02 ? state.setAndContinue(SPIN) : PlayState.STOP));
    }
}
