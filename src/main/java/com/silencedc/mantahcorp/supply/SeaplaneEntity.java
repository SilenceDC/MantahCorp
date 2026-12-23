package com.silencedc.mantahcorp.supply;

import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * Brings supplies. It follows a {@link FlightPath} by the clock of the world, so every client moves it itself and
 * smoothly. It is never saved: a plane that did not get through is simply sent again.
 */
public class SeaplaneEntity extends Entity implements GeoEntity {
    public enum Phase {
        ARRIVING, UNLOADING, TURNING, LEAVING;

        static final Phase[] VALUES = values();
    }

    private static final int TURN = 100;
    private static final int LEAST_STAY = 160;
    private static final int UNLOAD_INTERVAL = 20;
    private static final double SPLASHES = 0.15;

    private static final RawAnimation ENGINE = RawAnimation.begin().thenLoop("engine");
    private static final RawAnimation IDLING = RawAnimation.begin().thenLoop("idling");
    private static final RawAnimation AFLOAT = RawAnimation.begin().thenLoop("afloat");
    private static final RawAnimation HATCH = RawAnimation.begin().thenLoop("hatch");
    private static final RawAnimation FLYING = RawAnimation.begin().thenLoop("flying");

    private static final EntityDataAccessor<Vector3f> STOP = SynchedEntityData.defineId(SeaplaneEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Float> HEADING = SynchedEntityData.defineId(SeaplaneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DISTANCE = SynchedEntityData.defineId(SeaplaneEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(SeaplaneEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(SeaplaneEntity.class, EntityDataSerializers.LONG);

    private final AnimatableInstanceCache animations = GeckoLibUtil.createInstanceCache(this);
    private final List<ItemStack> cargo = new ArrayList<>();
    private BlockPos beacon = BlockPos.ZERO;

    public SeaplaneEntity(EntityType<? extends SeaplaneEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static SeaplaneEntity send(ServerLevel level, FlightPath path, BlockPos beacon, List<ItemStack> cargo) {
        SeaplaneEntity plane = new SeaplaneEntity(ModEntities.SEAPLANE.get(), level);
        plane.entityData.set(STOP, path.stop().toVector3f());
        plane.entityData.set(HEADING, path.heading());
        plane.entityData.set(DISTANCE, path.distance());
        plane.entityData.set(SINCE, level.getGameTime());
        plane.beacon = beacon.immutable();
        cargo.forEach(stack -> plane.cargo.add(stack.copy()));
        plane.follow();
        plane.setOldPosAndRot();
        level.addFreshEntity(plane);
        return plane;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(STOP, new Vector3f());
        builder.define(HEADING, 0F);
        builder.define(DISTANCE, 0F);
        builder.define(PHASE, (byte) 0);
        builder.define(SINCE, 0L);
    }

    public Phase phase() {
        return Phase.VALUES[entityData.get(PHASE)];
    }

    private FlightPath path() {
        return new FlightPath(new Vec3(entityData.get(STOP)), entityData.get(HEADING), entityData.get(DISTANCE));
    }

    public List<ItemStack> cargo() {
        return cargo;
    }

    /** On the water, and not in the air. */
    public boolean isAfloat() {
        return getY() - entityData.get(STOP).y < 0.05;
    }

    /** From 0 to 1, how hard its engine works. */
    public float power() {
        return switch (phase()) {
            case LEAVING -> 1;
            case ARRIVING -> isAfloat() ? 0.45F : 0.7F;
            case UNLOADING -> 0;
            case TURNING -> 0.4F;
        };
    }

    @Override
    public void tick() {
        super.tick();
        follow();
        if (level().isClientSide) {
            splash();
            return;
        }
        long ticks = level().getGameTime() - entityData.get(SINCE);
        switch (phase()) {
            case ARRIVING -> {
                if (ticks >= path().duration()) {
                    enter(Phase.UNLOADING);
                    playSound(ModSounds.PLANE_HATCH.get(), 1.2F, 1);
                    FacilityEvents.running().ifPresent(facility -> facility.flights().landed());
                }
            }
            case UNLOADING -> {
                boolean more = ticks % UNLOAD_INTERVAL != 0 || FacilityEvents.running().map(facility -> facility.flights().unload(this, beacon)).orElse(false);
                if (!more && ticks >= LEAST_STAY) {
                    FacilityEvents.running().ifPresent(facility -> facility.flights().delivered(this));
                    playSound(ModSounds.PLANE_HATCH.get(), 1.2F, 0.9F);
                    enter(Phase.TURNING);
                }
            }
            case TURNING -> {
                if (ticks >= TURN) {
                    enter(Phase.LEAVING);
                }
            }
            case LEAVING -> {
                if (ticks >= path().duration() || !((ServerLevel) level()).isPositionEntityTicking(blockPosition())) {
                    discard();
                }
            }
        }
    }

    private void enter(Phase phase) {
        entityData.set(SINCE, level().getGameTime());
        entityData.set(PHASE, (byte) phase.ordinal());
        follow();
    }

    /** Takes its place for this tick. */
    private void follow() {
        FlightPath path = path();
        double ticks = level().getGameTime() - entityData.get(SINCE);
        Phase phase = phase();
        double out = switch (phase) {
            case ARRIVING -> path.out(ticks);
            case UNLOADING, TURNING -> 0;
            case LEAVING -> path.out(path.duration() - ticks);
        };
        Vec3 at = path.at(out);
        setPos(at.x, at.y, at.z);
        float turned = switch (phase) {
            case ARRIVING, UNLOADING -> 0;
            case TURNING -> 180 * smooth(Mth.clamp(ticks / TURN, 0, 1));
            case LEAVING -> 180;
        };
        setYRot(path.yawIn() + turned);
        // Minecraft counts looking down as positive.
        setXRot(phase == Phase.ARRIVING || phase == Phase.LEAVING ? -FlightPath.pitch(out, phase == Phase.LEAVING) : 0);
    }

    private static float smooth(double t) {
        return (float) (t * t * (3 - 2 * t));
    }

    private void splash() {
        double speed = Math.hypot(getX() - xo, getZ() - zo);
        if (!isAfloat() || speed < SPLASHES) {
            return;
        }
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
        Vec3 side = new Vec3(-ahead.z, 0, ahead.x);
        for (int i = 0; i < 2 + speed * 8; i++) {
            Vec3 at = position().add(side.scale(random.nextBoolean() ? 1.6 : -1.6)).add(ahead.scale(random.nextDouble() * 5 - 3));
            level().addParticle(ParticleTypes.SPLASH, at.x, at.y + 0.1, at.z, side.x * (random.nextDouble() - 0.5), 0.3 * speed, side.z * (random.nextDouble() - 0.5));
            level().addParticle(ParticleTypes.CLOUD, at.x, at.y + 0.1, at.z, -ahead.x * 0.05, 0.04, -ahead.z * 0.05);
        }
    }

    /** The clients know the way, so positions from the server would only make it stutter. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    /** It makes its own spray. */
    @Override
    protected void doWaterSplashEffect() {}

    // --- Nobody can push, hit or save it ---

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 200 * 200;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(7, 3, 7);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    // --- Animation ---

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "engine", 10, state -> state.setAndContinue(phase() == Phase.UNLOADING ? IDLING : ENGINE)));
        controllers.add(new AnimationController<>(this, "body", 15, state -> state.setAndContinue(phase() == Phase.UNLOADING ? HATCH : isAfloat() ? AFLOAT : FLYING)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animations;
    }
}
