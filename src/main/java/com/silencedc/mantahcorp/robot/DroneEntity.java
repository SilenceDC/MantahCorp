package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvent;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The containment drone. Four of them surround an escaped dinosaur; see {@link FormationGoal}. */
public class DroneEntity extends SecurityRobot {
    /** Blocks per tick. */
    public static final double CRUISE = 0.25;
    public static final double FAST = 0.5;

    private static final double HOVER_HEIGHT = 2;
    private static final double WORKING_HEIGHT = 3;
    private static final double WALL_HEIGHT = 4;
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
    /** The wall it is part of: corners, whether they are closed, and its number in the row. Empty without one. */
    @Nullable
    private UUID wall;
    private List<BlockPos> wallCorners = List.of();
    private boolean wallClosed;
    private int wallIndex;
    /** What it did before that, and where. */
    private UnitOrder before = UnitOrder.STAY;
    @Nullable
    private BlockPos beforePost;
    /** Whether it is on duty there, where it should be, and whether it has been there since it came. */
    boolean onWall;
    boolean wallJoined;
    @Nullable
    Vec3 wallPlace;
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
    double factorFor(double pace) {
        return pace / CRUISE;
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

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3, new SupplyGoal(this));
        goalSelector.addGoal(4, new BarrierGoal(this));
    }

    // --- Walls ---

    /** Becomes part of a wall until it gets another order. */
    public void joinWall(UUID wall, List<BlockPos> corners, boolean closed, int index) {
        if (this.wall == null) {
            UnitOrder duty = dutyOrder();
            boolean goesOn = duty == UnitOrder.PATROL || duty == UnitOrder.ROUNDS || duty == UnitOrder.INSPECT;
            before = goesOn ? duty : UnitOrder.STAY;
            beforePost = post() != null && (goesOn || duty == UnitOrder.STAY) ? post() : postHere();
        }
        this.wall = wall;
        wallCorners = List.copyOf(corners);
        wallClosed = closed;
        wallIndex = index;
        wallJoined = false;
        wallPlace = null;
        unlink();
        super.order(UnitOrder.BARRIER, null);
    }

    @Override
    public boolean order(UnitOrder order, @Nullable UUID issuedBy) {
        if (order == UnitOrder.BARRIER) {
            return false; // A wall needs a shape, see joinWall.
        }
        if (wall == null) {
            return super.order(order, issuedBy);
        }
        // As if the wall had never been, or it would come back to it after charging.
        leaveWall();
        BlockPos home = post();
        boolean obeys = super.order(order, issuedBy);
        if (obeys && order == UnitOrder.ROUNDS) {
            resume(order, home);
        }
        return obeys;
    }

    /** Goes back to what it did before, where it did it. */
    public void leaveWall() {
        if (wall != null) {
            wall = null;
            wallCorners = List.of();
            unlink();
            if (order() == UnitOrder.BARRIER) {
                resume(before, beforePost);
            }
        }
    }

    /** The wall it belongs to, also while it charges. */
    public Optional<UUID> wallId() {
        return Optional.ofNullable(wall);
    }

    /** Empty while it is not on duty, for example because it charges. */
    public Optional<UUID> wall() {
        return onWall ? Optional.ofNullable(wall) : Optional.empty();
    }

    public List<BlockPos> wallCorners() {
        return wallCorners;
    }

    public boolean isWallClosed() {
        return wallClosed;
    }

    public int wallIndex() {
        return wallIndex;
    }

    public boolean holdsWall() {
        return onWall && wallJoined;
    }

    /** Above the ground there, and lower under a ceiling. */
    public void sendToWall(Vec3 ground) {
        Vec3 place = above(ground, WALL_HEIGHT);
        if (wallPlace == null || wallPlace.distanceToSqr(place) > 0.01) {
            wallPlace = place;
        }
    }

    /** For the map, which draws closed routes. The way back over the same points closes an open wall. */
    @Override
    public List<BlockPos> patrolRoute() {
        if (order() != UnitOrder.BARRIER || wallClosed || wallCorners.size() < 3) {
            return order() == UnitOrder.BARRIER ? wallCorners : super.patrolRoute();
        }
        List<BlockPos> there = new ArrayList<>(wallCorners);
        for (int i = wallCorners.size() - 2; i > 0; i--) {
            there.add(wallCorners.get(i));
        }
        return there;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (wall != null) {
            tag.putUUID("Wall", wall);
            tag.put("WallCorners", new LongArrayTag(wallCorners.stream().mapToLong(BlockPos::asLong).toArray()));
            tag.putBoolean("WallClosed", wallClosed);
            tag.putInt("WallIndex", wallIndex);
            tag.putString("BeforeWall", before.name());
            if (beforePost != null) {
                tag.putLong("BeforeWallPost", beforePost.asLong());
            }
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        wall = tag.hasUUID("Wall") ? tag.getUUID("Wall") : null;
        wallCorners = Arrays.stream(tag.getLongArray("WallCorners")).mapToObj(BlockPos::of).toList();
        wallClosed = tag.getBoolean("WallClosed");
        wallIndex = tag.getInt("WallIndex");
        before = Arrays.stream(UnitOrder.values()).filter(order -> order.name().equals(tag.getString("BeforeWall"))).findFirst().orElse(UnitOrder.STAY);
        beforePost = tag.contains("BeforeWallPost") ? BlockPos.of(tag.getLong("BeforeWallPost")) : null;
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

    /** Raises an energy barrier between this drone and another. At the end of an open wall that is the drone itself. */
    public void linkTo(DroneEntity other, float drop) {
        if (entityData.get(LINK) == 0) {
            playSound(ModSounds.BARRIER_ON.get(), 0.8F, 1);
        }
        entityData.set(LINK, other.getId());
        entityData.set(DROP, drop);
    }

    public void unlink() {
        if (entityData.get(LINK) != 0) {
            entityData.set(LINK, 0);
            playSound(ModSounds.BARRIER_OFF.get(), 0.8F, 1);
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

    // --- Sound. Rotors and barrier are loops, see MachineSounds ---

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected boolean growls() {
        return false;
    }

    /** Smaller, so it sounds brighter. */
    @Override
    public float getVoicePitch() {
        return super.getVoicePitch() * 1.35F;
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
