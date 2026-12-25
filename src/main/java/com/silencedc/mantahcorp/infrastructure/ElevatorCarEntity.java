package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModEntities;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * An elevator car between two floors. It takes its blocks out of the world, carries everyone in it, and
 * puts the blocks back at the other end.
 *
 * <p>People move themselves in Minecraft, so on each client the car carries the player of that client,
 * and on the server it carries everything else.
 */
public class ElevatorCarEntity extends Entity implements IEntityWithComplexSpawn {
    private static final float SPEED = 0.2F;
    private static final float INDUSTRIAL_SPEED = 0.12F;
    /** Entity and blocks overlap this long at both ends, so no client ever sees a gap or falls through one. */
    private static final int OVERLAP = 3;
    /** Placed and removed like a piston does it: without drops, and without bothering the neighbors. */
    private static final int SILENTLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_MOVE_BY_PISTON;
    private static final double OPEN_HEADROOM = 5;
    private static final int LOOK_AHEAD_INTERVAL = 4;

    private static final EntityDataAccessor<Float> FROM = SynchedEntityData.defineId(ElevatorCarEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TO = SynchedEntityData.defineId(ElevatorCarEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> WAITING = SynchedEntityData.defineId(ElevatorCarEntity.class, EntityDataSerializers.BOOLEAN);
    /** Where in the trip it was when anything above last changed. */
    private static final EntityDataAccessor<Integer> ELAPSED = SynchedEntityData.defineId(ElevatorCarEntity.class, EntityDataSerializers.INT);

    private CarBlocks blocks = CarBlocks.EMPTY;
    private UUID elevatorId = new UUID(0, 0);
    private int elapsed;
    private int origin;
    private boolean blocksTaken;
    private int landedFor;

    public ElevatorCarEntity(EntityType<? extends ElevatorCarEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        blocksBuilding = false;
    }

    public static ElevatorCarEntity of(ServerLevel level, ElevatorRecord elevator, int to) {
        BlockArea car = elevator.car();
        ElevatorCarEntity entity = new ElevatorCarEntity(ModEntities.ELEVATOR_CAR.get(), level);
        entity.blocks = CarBlocks.of(level, car);
        entity.elevatorId = elevator.id();
        entity.origin = elevator.y();
        entity.entityData.set(FROM, (float) elevator.y());
        entity.entityData.set(TO, (float) to);
        entity.setPos(car.min().getX() + car.sizeX() / 2.0, elevator.y(), car.min().getZ() + car.sizeZ() / 2.0);
        return entity;
    }

    /** False while something is in the way, and once it has arrived. */
    public boolean isMoving() {
        return tickCount > OVERLAP && !entityData.get(WAITING);
    }

    public CarBlocks blocks() {
        return blocks;
    }

    private Trip trip() {
        return new Trip(entityData.get(FROM), entityData.get(TO), blocks.sizeX() * blocks.sizeZ() > 16 ? INDUSTRIAL_SPEED : SPEED);
    }

    // --- Shape ---

    /** The floor of the car. It is what people stand on. */
    @Override
    protected AABB makeBoundingBox() {
        double x = blocks == null ? 0.5 : blocks.sizeX() / 2.0;
        double z = blocks == null ? 0.5 : blocks.sizeZ() / 2.0;
        return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + 1, getZ() + z);
    }

    /** The room above the floor that belongs to the car. */
    public AABB cabin() {
        AABB floor = getBoundingBox();
        return floor.setMinY(floor.maxY - 0.5).setMaxY(floor.minY + (blocks.sizeY() > 1 ? blocks.sizeY() : 1 + OPEN_HEADROOM));
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().expandTowards(0, blocks.sizeY(), 0);
    }

    /**
     * Solid for the player of a client only. A server that is a moment ahead would find that player
     * inside the floor, and keep pulling them back.
     */
    @Override
    public boolean canBeCollidedWith() {
        return level().isClientSide && !isRemoved();
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    /** Killing it would take the elevator and everyone in it along. */
    @Override
    public void kill() {}

    @Override
    public boolean isAttackable() {
        return false;
    }

    // --- Moving ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(FROM, 0F);
        builder.define(TO, 0F);
        builder.define(WAITING, false);
        builder.define(ELAPSED, 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (level().isClientSide && (ELAPSED.equals(key) || TO.equals(key))) {
            elapsed = entityData.get(ELAPSED);
        }
    }

    /** Clients calculate the height themselves. Positions from the server arrive too unevenly. */
    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {}

    @Override
    public void tick() {
        xo = getX();
        yo = getY();
        zo = getZ();
        firstTick = false;
        Trip trip = trip();
        boolean started = tickCount > OVERLAP;
        if (level() instanceof ServerLevel level) {
            if (!blocksTaken && started) {
                takeBlocks(level);
            }
            if (landedFor > 0) {
                if (++landedFor > OVERLAP) {
                    discard();
                }
                carry(0);
                return;
            }
            if (started && tickCount % LOOK_AHEAD_INTERVAL == 0) {
                lookAhead(level, trip);
                trip = trip();
            }
        }
        if (started && !entityData.get(WAITING) && elapsed < trip.duration()) {
            elapsed++;
        }
        double before = getY();
        setPos(getX(), trip.height(elapsed), getZ());
        carry(getY() - before);
        if (level() instanceof ServerLevel level) {
            if (elapsed >= trip.duration()) {
                land(level);
            }
        }
    }

    private void change(float from, float to, int elapsed, boolean waiting) {
        this.elapsed = elapsed;
        entityData.set(FROM, from);
        entityData.set(TO, to);
        entityData.set(WAITING, waiting);
        entityData.set(ELAPSED, elapsed);
    }

    /** Waits for anyone in the way, and turns back if a block is. */
    private void lookAhead(ServerLevel level, Trip trip) {
        if (elapsed >= trip.duration()) {
            return;
        }
        boolean up = trip.to() > trip.from();
        AABB floor = getBoundingBox();
        double top = floor.minY + Math.max(blocks.sizeY(), 1);
        AABB ahead = up ? floor.setMinY(top).setMaxY(top + 1) : floor.setMinY(floor.minY - 1).setMaxY(floor.minY);
        AABB cabin = cabin();
        boolean someone = !level.getEntitiesOfClass(LivingEntity.class, ahead.deflate(0.1),
                entity -> entity.isAlive() && !entity.isSpectator() && (blocks.sizeY() > 1 || !up) && !cabin.contains(entity.position())).isEmpty();
        boolean waiting = entityData.get(WAITING);
        if (someone != waiting) {
            change(trip.from(), trip.to(), elapsed, someone);
        }
        if (someone) {
            return;
        }
        int next = up ? Mth.floor(top + 0.5) : Mth.floor(floor.minY - 0.5);
        int goal = Math.round(trip.to());
        if (up ? next > goal + blocks.sizeY() - 1 : next < goal) {
            return;
        }
        BlockPos corner = corner(next);
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(blocks.sizeX() - 1, 0, blocks.sizeZ() - 1))) {
            if (!isFree(level, pos)) {
                if (goal != origin) {
                    change((float) getY(), origin, 0, false);
                } else {
                    change(trip.from(), trip.to(), elapsed, true); // Blocked on both sides. It waits.
                }
                return;
            }
        }
    }

    /** True if a car may pass through and replace what is there. */
    public static boolean isFree(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    // --- Passengers ---

    private void carry(double up) {
        AABB cabin = cabin();
        double floor = getBoundingBox().maxY;
        for (Entity entity : passengers(cabin.expandTowards(0, -Math.abs(up), 0).inflate(0.01))) {
            if (entity instanceof Player player) {
                carryPlayer(player, floor);
            } else if (entity.getControllingPassenger() instanceof Player driver) {
                // A client moves the vehicle its player drives, just like the player.
                if (driver instanceof ServerPlayer serverPlayer) {
                    serverPlayer.connection.aboveGroundVehicleTickCount = 0;
                } else if (driver.isLocalPlayer()) {
                    carryOther(entity, floor, up);
                }
            } else if (!level().isClientSide) {
                carryOther(entity, floor, up);
            }
            entity.resetFallDistance();
        }
    }

    private List<Entity> passengers(AABB cabin) {
        return level().getEntities(this, cabin, entity -> (entity instanceof LivingEntity || entity instanceof ItemEntity || entity instanceof VehicleEntity)
                && !entity.isPassenger() && !entity.isSpectator()
                // Somebody who only leans in from a landing is not a passenger.
                && entity.getX() > cabin.minX && entity.getX() < cabin.maxX && entity.getZ() > cabin.minZ && entity.getZ() < cabin.maxZ);
    }

    /**
     * Client only, after everything has moved. Positions from the server are a little old when they
     * arrive, and would make passengers sink into the floor and jump back up. Here the height of the
     * floor is known exactly, for this tick and the last one.
     */
    public void settlePassengers() {
        double floor = getBoundingBox().maxY;
        double before = floor + yOld - getY();
        for (Entity entity : passengers(cabin().inflate(0, 0.6, 0))) {
            if (!(entity instanceof Player player && player.isLocalPlayer()) && !entity.isNoGravity()) {
                entity.setPos(entity.getX(), floor, entity.getZ());
                entity.yo = before;
                entity.yOld = before;
                for (Entity rider : entity.getPassengers()) {
                    entity.positionRider(rider);
                    rider.yo = rider.getY() + before - floor;
                    rider.yOld = rider.yo;
                }
            }
        }
    }

    private void carryPlayer(Player player, double floor) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.connection.aboveGroundTickCount = 0;
        } else if (player.isLocalPlayer() && !player.getAbilities().flying) {
            Vec3 at = inside(player);
            boolean standing = player.getY() < floor + 0.02 || player.getDeltaMovement().y <= 0 && player.getY() < floor + 0.3;
            player.setPos(at.x, standing ? floor : player.getY(), at.z);
            if (standing) {
                player.setDeltaMovement(player.getDeltaMovement().multiply(1, 0, 1));
                player.setOnGround(true);
            }
        }
    }

    private void carryOther(Entity entity, double floor, double up) {
        boolean flying = entity.isNoGravity();
        double y = flying ? Math.max(floor, entity.getY() + up) : floor;
        Vec3 at = inside(entity);
        entity.setPos(at.x, y, at.z);
        if (entity instanceof Mob animal && !(animal instanceof SecurityRobot)) {
            // It planned its way on the old floor, and would follow it over the edge of the new one.
            animal.getNavigation().stop();
        }
        if (!flying) {
            entity.setDeltaMovement(entity.getDeltaMovement().multiply(1, 0, 1));
            entity.setOnGround(true);
        }
    }

    /** Keeps passengers away from the shaft, and out of the walls of the car if it has any. */
    private Vec3 inside(Entity entity) {
        AABB box = getBoundingBox();
        double half = entity.getBbWidth() / 2 + 0.01;
        int lastX = blocks.sizeX() - 1;
        int lastZ = blocks.sizeZ() - 1;
        double west = box.minX + half + (blocks.hasWall(0, 0, 0, lastZ) ? 1 : 0);
        double east = box.maxX - half - (blocks.hasWall(lastX, lastX, 0, lastZ) ? 1 : 0);
        double north = box.minZ + half + (blocks.hasWall(0, lastX, 0, 0) ? 1 : 0);
        double south = box.maxZ - half - (blocks.hasWall(0, lastX, lastZ, lastZ) ? 1 : 0);
        return new Vec3(west < east ? Mth.clamp(entity.getX(), west, east) : box.getCenter().x, entity.getY(),
                north < south ? Mth.clamp(entity.getZ(), north, south) : box.getCenter().z);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer && hand == InteractionHand.MAIN_HAND) {
            FacilityEvents.running().ifPresent(facility -> facility.elevators().elevator(elevatorId)
                    .ifPresent(elevator -> facility.elevators().offer(serverPlayer, elevator)));
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // --- Blocks ---

    private BlockPos corner(int y) {
        return new BlockPos(Mth.floor(getX() - blocks.sizeX() / 2.0 + 0.25), y, Mth.floor(getZ() - blocks.sizeZ() / 2.0 + 0.25));
    }

    private void takeBlocks(ServerLevel level) {
        blocksTaken = true;
        BlockPos corner = corner(origin);
        forEachBlock((at, state) -> level.setBlock(corner.offset(at), Blocks.AIR.defaultBlockState(), SILENTLY));
    }

    private void land(ServerLevel level) {
        int y = Math.round(entityData.get(TO));
        BlockPos corner = corner(y);
        forEachBlock((at, state) -> {
            BlockPos pos = corner.offset(at);
            if (!isFree(level, pos)) {
                Block.dropResources(level.getBlockState(pos), level, pos);
            }
            level.setBlock(pos, state, SILENTLY);
        });
        landedFor = 1;
        level.playSound(null, getX(), getY() + 1, getZ(), ModSounds.ELEVATOR_ARRIVE.get(), SoundSource.BLOCKS, 0.8F, 1);
        FacilityEvents.running().ifPresent(facility -> facility.elevators().arrived(elevatorId, y));
    }

    private void forEachBlock(BiConsumer<BlockPos, BlockState> action) {
        for (BlockPos at : BlockPos.betweenClosed(0, 0, 0, blocks.sizeX() - 1, blocks.sizeY() - 1, blocks.sizeZ() - 1)) {
            BlockState state = blocks.at(at.getX(), at.getY(), at.getZ());
            if (!state.isAir()) {
                action.accept(at, state);
            }
        }
    }

    // --- Saving and sending ---

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Car", blocks.save());
        tag.putUUID("Elevator", elevatorId);
        tag.putInt("Origin", origin);
        tag.putFloat("From", entityData.get(FROM));
        tag.putFloat("To", entityData.get(TO));
        tag.putInt("Elapsed", elapsed);
        tag.putBoolean("BlocksTaken", blocksTaken);
        tag.putInt("LandedFor", landedFor);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        blocks = CarBlocks.load(level().holderLookup(Registries.BLOCK), tag.getCompound("Car"));
        elevatorId = tag.hasUUID("Elevator") ? tag.getUUID("Elevator") : elevatorId;
        origin = tag.getInt("Origin");
        blocksTaken = tag.getBoolean("BlocksTaken");
        landedFor = tag.getInt("LandedFor");
        change(tag.getFloat("From"), tag.getFloat("To"), tag.getInt("Elapsed"), false);
        setBoundingBox(makeBoundingBox());
    }

    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buffer) {
        blocks.write(buffer);
        buffer.writeVarInt(elapsed);
        buffer.writeBoolean(tickCount > OVERLAP);
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buffer) {
        blocks = CarBlocks.read(buffer);
        elapsed = buffer.readVarInt();
        if (buffer.readBoolean()) {
            tickCount = OVERLAP + 1;
        }
        setBoundingBox(makeBoundingBox());
    }
}
