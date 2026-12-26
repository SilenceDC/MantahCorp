package com.silencedc.mantahcorp.vehicle;

import net.neoforged.neoforge.fluids.FluidType;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.vehicle.Motor.Ground;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.Optional;

/**
 * A car. Whoever sits in the first seat drives it, on their own client like a boat. On a trip that
 * {@link com.silencedc.mantahcorp.facility.Chauffeur} plans, the server drives it, with or without people in it.
 */
public class VehicleEntity extends Entity implements GeoEntity {
    private static final double GRAVITY = 0.08;
    private static final float CLIMBS = 1.1F;
    /** So deep it floats, and hardly gets on. */
    private static final double DEEP = 0.7;
    private static final double AFLOAT = 0.15;
    private static final double OUT_OF_WATER = 0.35;
    private static final double BUMP = 0.3;
    /** How deep a boat sits in the water, and how high it is with nothing under its keel. */
    private static final double DRAFT = 0.42;
    private static final double AGROUND = 0.04;
    /** At the surface so much of a submarine is under water. */
    private static final double SURFACED = 1.7;
    private static final double RISE = 0.2;
    private static final int BREATHES = 100;
    private static final int REPORT_INTERVAL = 20;
    private static final int HORN_INTERVAL = 12;
    /** Somebody who holds the pedal this long wants to drive. */
    private static final int TAKES_OVER = 6;

    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.INT);
    /** Where it is going by itself. */
    private static final EntityDataAccessor<Optional<BlockPos>> GOAL = SynchedEntityData.defineId(VehicleEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final VehicleModel model;
    private double speed;
    @Nullable
    private Vec3 aim;
    private double pace;
    private int pedal;
    private long hornAt;
    @Nullable
    private Vec3 lastPlace;
    private float riderTurn;
    /** Up is 1 and down is -1. The client of the driver sets it. */
    private int rise;

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYRot;
    private double lerpXRot;

    /** What the client shows. */
    private float rolled;
    private float oldRolled;
    private float wheel;
    private float oldWheel;
    private float tilt;
    private float oldTilt;
    private double shownSpeed;
    private boolean braking;
    private boolean lit;

    public VehicleEntity(EntityType<? extends VehicleEntity> type, Level level, VehicleModel model) {
        super(type, level);
        this.model = model;
        blocksBuilding = true;
        entityData.set(COLOR, model.color());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, 0xFFFFFF);
        builder.define(GOAL, Optional.empty());
    }

    public VehicleModel model() {
        return model;
    }

    public int color() {
        return entityData.get(COLOR);
    }

    public void paint(int color) {
        entityData.set(COLOR, color & 0xFFFFFF);
    }

    // --- Trips ---

    /** Where it is driving by itself, or empty. */
    public Optional<BlockPos> goal() {
        return entityData.get(GOAL);
    }

    /** From now on it drives by itself, or not any more. */
    public void setGoal(@Nullable BlockPos goal) {
        entityData.set(GOAL, Optional.ofNullable(goal));
        aim = null;
        pedal = 0;
    }

    /** Toward a place, until told otherwise. */
    public void steerTo(Vec3 place, double pace) {
        aim = place;
        this.pace = pace;
    }

    public void hold() {
        aim = null;
    }

    /** Turns where it stands. True once it looks there. */
    public boolean turnTo(float yaw) {
        aim = null;
        setYRot(Mth.approachDegrees(getYRot(), yaw, 3));
        return Math.abs(Mth.wrapDegrees(yaw - getYRot())) < 1;
    }

    /** For a submarine: up is 1, down is -1. */
    public void setRise(int rise) {
        this.rise = rise;
    }

    public boolean isWaterborne() {
        return model.medium() != VehicleModel.Medium.LAND;
    }

    /** People stay in their seats under water. */
    @Override
    public boolean canBeRiddenUnderFluidType(FluidType type, Entity rider) {
        return true;
    }

    public double speed() {
        return speed;
    }

    // --- Seats ---

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && getPassengers().size() < model.seats().size();
    }

    @Nullable
    @Override
    public LivingEntity getControllingPassenger() {
        return goal().isEmpty() && getFirstPassenger() instanceof Player player ? player : null;
    }

    /** Turns an offset to the left, up and forward into the direction the car points. */
    private Vec3 turned(Vec3 offset) {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        float nose = tilt * Mth.DEG_TO_RAD;
        double up = offset.y * Mth.cos(nose) + offset.z * Mth.sin(nose);
        double ahead = offset.z * Mth.cos(nose) - offset.y * Mth.sin(nose);
        return new Vec3(Mth.cos(yaw) * offset.x - Mth.sin(yaw) * ahead, up, Mth.sin(yaw) * offset.x + Mth.cos(yaw) * ahead);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        int index = getPassengers().indexOf(passenger);
        if (index < 0) {
            return;
        }
        Vec3 at = position().add(turned(model.seats().get(Math.min(index, model.seats().size() - 1))));
        move.accept(passenger, at.x, at.y, at.z);
        // Whoever looks out turns with the car, once in each tick.
        if (passenger instanceof Player player && player.isLocalPlayer()) {
            player.setYRot(player.getYRot() + riderTurn);
            player.setYHeadRot(player.getYHeadRot() + riderTurn);
            riderTurn = 0;
        }
        passenger.setYBodyRot(getYRot());
    }

    @Override
    protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (level().isClientSide) {
            return;
        }
        passenger.setYRot(getYRot());
        playSound(ModSounds.VEHICLE_DOOR.get(), 0.7F, 1);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        for (double side : new double[]{1, -1}) {
            for (double forward : new double[]{0.4, -1.4, 1.6}) {
                for (double up : new double[]{0.05, 1.05, -0.95}) {
                    Vec3 beside = position().add(turned(new Vec3(side * (getBbWidth() / 2 + 0.6), up, forward)));
                    AABB box = passenger.getDimensions(passenger.getPose()).makeBoundingBox(beside);
                    if (level().noBlockCollision(passenger, box) && !level().noBlockCollision(passenger, box.move(0, -1.1, 0))) {
                        return beside;
                    }
                }
            }
        }
        return position().add(0, 0.1, 0);
    }

    // --- Use ---

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.getItem() instanceof DyeItem dye) {
            if (!level().isClientSide) {
                paint(dye.getDyeColor().getTextureDiffuseColor());
                held.consume(1, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME)) {
            if (!level().isClientSide) {
                setCustomName(held.getHoverName());
                held.consume(1, player);
            }
            return InteractionResult.sidedSuccess(level().isClientSide);
        }
        if (player.isSecondaryUseActive() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        if (!level().isClientSide && !player.startRiding(this)) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.vehicle.full"), true);
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    /** Only packed on purpose: sneak and hit. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isRemoved()) {
            return false;
        }
        if (source.getDirectEntity() instanceof Player player && player.isShiftKeyDown()) {
            if (isVehicle()) {
                player.displayClientMessage(Component.translatable("message.mantahcorp.vehicle.occupied"), true);
                return false;
            }
            if (!player.getAbilities().instabuild || !player.getInventory().contains(new ItemStack(ModItems.vehicle(model)))) {
                spawnAtLocation(packed());
            }
            discard();
            return true;
        }
        return false;
    }

    private ItemStack packed() {
        ItemStack stack = new ItemStack(ModItems.vehicle(model));
        if (color() != model.color()) {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color(), false));
        }
        if (hasCustomName()) {
            stack.set(DataComponents.CUSTOM_NAME, getCustomName());
        }
        return stack;
    }

    @Override
    public ItemStack getPickedResult(HitResult target) {
        return packed();
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    public void horn(ServerPlayer driver) {
        if (getFirstPassenger() == driver && level().getGameTime() >= hornAt) {
            hornAt = level().getGameTime() + HORN_INTERVAL;
            playSound(ModSounds.VEHICLE_HORN.get(), 2, model == VehicleModel.POLAR_CRAWLER ? 0.7F : model == VehicleModel.SNOWMOBILE ? 1.35F : 1);
        }
    }

    // --- Driving ---

    @Override
    public float maxUpStep() {
        return CLIMBS;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    /** It makes no steps. */
    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.NONE;
    }

    @Override
    public boolean isPushedByFluid() {
        return false;
    }

    private Vec3 forward() {
        float yaw = getYRot() * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
    }

    private Ground ground() {
        for (BlockPos pos : List.of(BlockPos.containing(getX(), getY() + 0.1, getZ()), BlockPos.containing(getX(), getY() - 0.3, getZ()))) {
            BlockState state = level().getBlockState(pos);
            if (state.is(BlockTags.SNOW) || state.is(BlockTags.ICE)) {
                return Ground.SNOW;
            }
            if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)) {
                return Ground.EARTH;
            }
        }
        return Ground.HARD;
    }

    @Override
    public void tick() {
        super.tick();
        follow();
        if (!level().isClientSide && goal().isPresent() && getFirstPassenger() instanceof Player player) {
            pedal = Math.abs(player.zza) > 0.1 ? pedal + 1 : 0;
            if (pedal > TAKES_OVER) {
                FacilityEvents.running().ifPresent(facility -> facility.chauffeur().takeOver(this));
            }
        }
        if (isControlledByLocalInstance()) {
            if (getControllingPassenger() instanceof Player driver) {
                driveByHand(driver);
            } else if (goal().isPresent()) {
                driveByItself();
            } else {
                speed = model.motor().next(speed, 0, model.motor().top());
            }
            move();
        } else {
            setDeltaMovement(Vec3.ZERO);
            if (!level().isClientSide) {
                speed = 0;
            }
        }
        if (level().isClientSide) {
            riderTurn = Mth.wrapDegrees(getYRot() - yRotO);
            show(new Vec3(xo, yo, zo));
        } else {
            pushAside();
            if (model.medium() == VehicleModel.Medium.DIVES && tickCount % 20 == 0 && isEyeInFluid(FluidTags.WATER)) {
                for (Entity passenger : getPassengers()) {
                    if (passenger instanceof Player player) {
                        player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, BREATHES, 0, true, false, false));
                        player.setAirSupply(player.getMaxAirSupply());
                    }
                }
            }
            if ((tickCount + getId()) % REPORT_INTERVAL == 1) {
                FacilityEvents.running().ifPresent(facility -> facility.chauffeur().seen(this));
            }
        }
    }

    private void driveByHand(Player driver) {
        Motor motor = model.motor();
        double top = isWaterborne() ? getFluidHeight(FluidTags.WATER) > 0.1 ? motor.top() : AGROUND : isDeep() ? AFLOAT : motor.top(ground());
        speed = motor.next(speed, driver.zza, top);
        double turn = motor.turn(speed, model == VehicleModel.POLAR_CRAWLER || model.medium() == VehicleModel.Medium.DIVES) * driver.xxa;
        setYRot((float) (getYRot() - (speed < 0 ? -turn : turn)));
    }

    /** It turns a little better than a person could, because nobody likes to wait for three point turns. */
    private void driveByItself() {
        Motor motor = model.motor();
        Vec3 off = aim == null ? Vec3.ZERO : aim.subtract(position()).multiply(1, 0, 1);
        if (off.length() < 0.35) {
            speed = motor.approach(speed, 0);
            return;
        }
        float yaw = (float) (Mth.atan2(off.z, off.x) * Mth.RAD_TO_DEG) - 90;
        float away = Mth.wrapDegrees(yaw - getYRot());
        double turn = Math.min(Math.abs(away), 2.5 + Math.abs(speed) * 7);
        setYRot((float) (getYRot() + Math.signum(away) * turn));
        double top = isDeep() ? AFLOAT : Math.min(pace, motor.top(ground()));
        speed = motor.approach(speed, top * Mth.clamp(1.15 - Math.abs(away) / 45, 0, 1));
    }

    private boolean isDeep() {
        return getFluidHeight(FluidTags.WATER) > DEEP;
    }

    private void move() {
        double fall = Math.max(getDeltaMovement().y - GRAVITY, -2.5);
        if (isDeep()) {
            fall = Mth.clamp(getDeltaMovement().y * 0.6 + (getFluidHeight(FluidTags.WATER) - DEEP) * 0.1, -0.1, 0.15);
        }
        if (isWaterborne()) {
            fall = floating();
        } else if (isInWater() && horizontalCollision) {
            fall = OUT_OF_WATER;
        }
        Vec3 ahead = forward();
        if (speed > 0 && goal().isEmpty() && hitsAhead(ahead)) {
            bump();
            speed = 0;
        }
        Vec3 before = position();
        setDeltaMovement(ahead.x * speed, fall, ahead.z * speed);
        move(MoverType.SELF, getDeltaMovement());
        if (horizontalCollision) {
            double went = position().subtract(before).dot(ahead);
            if (Math.abs(speed) - Math.abs(went) > BUMP) {
                bump();
            }
            speed = Math.abs(went) < Math.abs(speed) ? went : speed;
        }
        resetFallDistance();
    }

    /** Up or down for something that belongs into the water. */
    private double floating() {
        double deep = getFluidHeight(FluidTags.WATER);
        double now = getDeltaMovement().y;
        if (deep <= 0.02) {
            return Math.max(now - GRAVITY, -2.5);
        }
        if (model.medium() == VehicleModel.Medium.SURFACE) {
            return Mth.clamp(now * 0.7 + (deep - DRAFT) * 0.1, -0.2, 0.2);
        }
        double wanted = 0;
        if (getControllingPassenger() instanceof Player driver) {
            // It goes where the driver looks. The keys lift and lower it on the spot.
            wanted = rise * RISE - (Math.abs(driver.zza) > 0.1 ? Math.abs(speed) * Mth.sin(driver.getXRot() * Mth.DEG_TO_RAD) * Math.signum(speed) : 0);
        }
        if (deep < SURFACED) {
            wanted = Math.min(wanted, (deep - SURFACED) * 0.12);
        }
        return Mth.lerp(0.15, now, wanted);
    }

    private void bump() {
        if (speed > BUMP) {
            level().playLocalSound(getX(), getY(), getZ(), ModSounds.VEHICLE_BUMP.get(), getSoundSource(), 0.8F, 1, false);
        }
    }

    /** The nose reaches out in front of the part that collides. A wall stops it, and a slope does not. */
    private boolean hitsAhead(Vec3 ahead) {
        double reach = model.length() / 2 - 0.4 + speed;
        Vec3 nose = position().add(ahead.scale(reach));
        Vec3 near = position().add(ahead.scale(getBbWidth() / 2 + 0.4));
        AABB low = AABB.ofSize(near.add(0, 0.5, 0), 0.4, 0.6, 0.4);
        if (!level().noBlockCollision(this, low)) {
            return false;
        }
        return !level().noBlockCollision(this, AABB.ofSize(nose.add(0, 1.4, 0), 0.8, 0.5, 0.8));
    }

    /** People and small animals in the way are pushed aside, and nobody gets hurt. */
    private void pushAside() {
        // Not the position of the last tick, because a client may have moved it between ticks.
        Vec3 went = lastPlace == null ? Vec3.ZERO : position().subtract(lastPlace).multiply(1, 0, 1);
        lastPlace = position();
        if (went.length() < 0.15 || went.length() > 4) {
            return;
        }
        for (LivingEntity entity : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().move(went).inflate(0.3),
                entity -> !entity.isPassenger() && entity.isPushable() && entity.getBbWidth() < 1.3)) {
            Vec3 off = entity.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.35);
            entity.push(off.x + went.x * 0.4, 0.12, off.z + went.z * 0.4);
            entity.hurtMarked = true;
        }
    }

    // --- What clients see ---

    private void follow() {
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            syncPacketPositionCodec(getX(), getY(), getZ());
        }
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYRot, lerpXRot);
            lerpSteps--;
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYRot = yRot;
        lerpXRot = xRot;
        lerpSteps = Math.max(steps, 3);
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    public float lerpTargetXRot() {
        return lerpSteps > 0 ? (float) lerpXRot : getXRot();
    }

    @Override
    public float lerpTargetYRot() {
        return lerpSteps > 0 ? (float) lerpYRot : getYRot();
    }

    private void show(Vec3 before) {
        double went = position().subtract(before).dot(forward());
        oldRolled = rolled;
        rolled += (float) went;
        braking = Math.abs(went) < Math.abs(shownSpeed) - 0.004 || !isVehicle() && Math.abs(went) < 0.01;
        shownSpeed = Mth.lerp(0.4, shownSpeed, went);
        float turned = Mth.wrapDegrees(getYRot() - yRotO);
        float wanted = getControllingPassenger() instanceof Player driver && driver.isLocalPlayer() ? -driver.xxa * 30
                : Math.abs(went) > 0.02 ? Mth.clamp((float) (turned / went) * 3.5F, -30, 30) : 0;
        oldWheel = wheel;
        wheel = Mth.lerp(0.3F, wheel, wanted);
        oldTilt = tilt;
        double reach = model.length() / 2 - 1;
        double front = height(forward().scale(reach));
        double back = height(forward().scale(-reach));
        float leans = (float) (Mth.atan2(front - back, 2 * reach) * Mth.RAD_TO_DEG);
        if (isWaterborne()) {
            boolean wet = getFluidHeight(FluidTags.WATER) > 0.1;
            // A boat lifts its nose when it is fast, and rocks. A submarine points where it goes.
            leans = !wet ? 0 : model.medium() == VehicleModel.Medium.SURFACE ? (float) (Math.max(0, went) * 7 + Mth.sin(tickCount * 0.07F) * 1.2)
                    : Mth.clamp((float) (Mth.atan2(getY() - before.y, Math.max(0.15, Math.abs(went))) * Mth.RAD_TO_DEG) * 0.6F, -22, 22);
            if (wet && Math.abs(went) > 0.08) {
                boolean under = isUnderWater();
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 at = position().add(turned(new Vec3(side * getBbWidth() * 0.35, under ? 0.5 : DRAFT, -reach - 0.6)));
                    level().addParticle(under ? ParticleTypes.BUBBLE : ParticleTypes.SPLASH, at.x, at.y, at.z, random.nextGaussian() * 0.08, 0.08, random.nextGaussian() * 0.08);
                }
            }
        }
        tilt = Mth.lerp(isWaterborne() ? 0.1F : 0.25F, tilt, leans);
        if (tickCount % 10 == 0) {
            BlockPos pos = blockPosition().above();
            boolean night = Mth.cos(level().getTimeOfDay(1) * Mth.TWO_PI) < 0.1 || level().getBrightness(LightLayer.SKY, pos) < 6;
            lit = isVehicle() && night;
        }
        if (!isWaterborne() && Math.abs(went) > 0.2 && ground() == Ground.SNOW) {
            for (int side = -1; side <= 1; side += 2) {
                Vec3 at = position().add(turned(new Vec3(side * getBbWidth() * 0.4, 0.1, -reach)));
                level().addParticle(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, random.nextGaussian() * 0.05, 0.1 + Math.abs(went) * 0.15, random.nextGaussian() * 0.05);
            }
        }
    }

    /** Of the ground there, compared to the car. */
    private double height(Vec3 off) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int up = 1; up >= -2; up--) {
            pos.set(getX() + off.x, getY() + up + 0.01, getZ() + off.z);
            VoxelShape shape = level().getBlockState(pos).getCollisionShape(level(), pos);
            if (!shape.isEmpty()) {
                return Mth.clamp(pos.getY() + shape.max(Direction.Axis.Y) - getY(), -1.2, 1.2);
            }
        }
        return 0;
    }

    /** How far it has rolled, in blocks. */
    public float rolled(float partialTick) {
        return Mth.lerp(partialTick, oldRolled, rolled);
    }

    /** In degrees, to the right. */
    public float wheel(float partialTick) {
        return Mth.lerp(partialTick, oldWheel, wheel);
    }

    /** In degrees, nose up. */
    public float tilt(float partialTick) {
        return Mth.lerp(partialTick, oldTilt, tilt);
    }

    public double shownSpeed() {
        return shownSpeed;
    }

    public boolean isBraking() {
        return braking;
    }

    public boolean isLit() {
        return lit;
    }

    public boolean isRunning() {
        return isVehicle() || goal().isPresent();
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(model.length() / 2);
    }

    // --- Saving ---

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Color", color());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Color")) {
            paint(tag.getInt("Color"));
        }
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide && reason.shouldDestroy()) {
            FacilityEvents.running().ifPresent(facility -> facility.chauffeur().forget(getUUID()));
        }
        super.remove(reason);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {}

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }
}
