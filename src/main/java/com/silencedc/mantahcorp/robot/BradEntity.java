package com.silencedc.mantahcorp.robot;

import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/** The normal B.R.A.D.: a quadruped that patrols, tracks and reports. */
public class BradEntity extends SecurityRobot {
    /** Printed by tools/models/brad.py; see {@link SecurityRobot#walkPace}. */
    public static final double WALK_PACE = 0.0792;
    public static final double RUN_PACE = 0.2431;

    public BradEntity(EntityType<? extends BradEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createRobotAttributes(WALK_PACE).add(Attributes.MAX_HEALTH, 40).add(Attributes.ARMOR, 10);
    }

    // --- Medical care ---

    private static final EntityDataAccessor<Integer> SCANNED = SynchedEntityData.defineId(BradEntity.class, EntityDataSerializers.INT);

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SCANNED, -1);
    }

    void scan(@Nullable Entity patient) {
        entityData.set(SCANNED, patient == null ? -1 : patient.getId());
    }

    /** The patient it scans right now. */
    @Nullable
    public Entity scanned() {
        int id = entityData.get(SCANNED);
        return id < 0 ? null : level().getEntity(id);
    }

    // --- Driving a transporter ---

    @Nullable
    private UUID transporter;

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(3, new SupplyGoal(this));
        goalSelector.addGoal(1, new DriveGoal(this));
    }

    /** Makes this its job. It goes there by itself and stays until it gets another order. */
    public void drive(TransporterEntity transporter) {
        order(UnitOrder.STAY, null);
        this.transporter = transporter.getUUID();
    }

    boolean isDriver() {
        return transporter != null;
    }

    Optional<TransporterEntity> transporter() {
        return transporter != null && level() instanceof ServerLevel level && level.getEntity(transporter) instanceof TransporterEntity truck
                ? Optional.of(truck) : Optional.empty();
    }

    void stopDriving() {
        transporter = null;
        if (getVehicle() instanceof TransporterEntity) {
            stopRiding();
        }
    }

    /** Any new order ends the old job. */
    @Override
    public boolean order(UnitOrder order, @Nullable UUID issuedBy) {
        if (!super.order(order, issuedBy)) {
            return false;
        }
        stopDriving();
        return true;
    }

    @Override
    public boolean isOperational() {
        return !isDriver() && super.isOperational();
    }

    @Override
    public String activity() {
        return isDriver() && hasPower() ? "driving" : super.activity();
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && getVehicle() instanceof TransporterEntity) {
            setBattery(batteryLevel() + CHARGE_RATE); // It is plugged in.
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (transporter != null) {
            tag.putUUID("Transporter", transporter);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        transporter = tag.hasUUID("Transporter") ? tag.getUUID("Transporter") : null;
    }

    @Override
    public UnitType unitType() {
        return UnitType.BRAD;
    }

    @Override
    protected double walkPace() {
        return WALK_PACE;
    }

    @Override
    protected double runPace() {
        return RUN_PACE;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(ModSounds.BRAD_STEP.get(), 0.4F, stepPitch());
    }
}
