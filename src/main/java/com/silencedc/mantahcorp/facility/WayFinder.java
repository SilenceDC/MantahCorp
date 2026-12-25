package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.core.BlockArea;
import com.silencedc.mantahcorp.dome.DomeRoute.Traveller;
import com.silencedc.mantahcorp.infrastructure.DoorBlock;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorPhase;
import com.silencedc.mantahcorp.infrastructure.ElevatorRecord;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import com.silencedc.mantahcorp.route.Lift;
import com.silencedc.mantahcorp.route.Route;
import com.silencedc.mantahcorp.route.RouteSearch;
import com.silencedc.mantahcorp.route.RouteSearch.State;
import com.silencedc.mantahcorp.route.Terrain;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Finds ways through the whole facility for robots and for dinosaurs that are led. {@link RouteSearch} does the
 * thinking, and this shows it the world and spreads the work over time. Land that is not loaded is loaded for it, as
 * long as it is close to something the facility knows.
 */
public final class WayFinder {
    /** Places looked at in each tick, by all searches together. */
    private static final int WORK = 2500;
    private static final int AT_A_TIME = 4;
    private static final int LIMIT = 700_000;
    private static final int MOST_CHUNKS = 900;
    private static final int ESTATE = 96;
    /** Nobody has asked for the result for this long. */
    private static final int FORGET = 100;
    private static final int ACCOMPANY_INTERVAL = 40;
    private static final int ASKS_WITHIN = 100;
    private static final long FETCHED_FOR = 60_000;
    /** Drones hover up to this high above the ground. */
    private static final int HOVER = 16;
    private static final double THIN = 0.26;

    private static final TicketType<ChunkPos> LOOKING = TicketType.create("mantahcorp_route", Comparator.comparingLong(ChunkPos::toLong), 200);
    private static final TicketType<ChunkPos> TRAVELLING = TicketType.create("mantahcorp_travel", Comparator.comparingLong(ChunkPos::toLong), 100);

    /** A question that is being answered. Ask it for its {@link #state} now and then, or it is dropped. */
    public final class Search {
        private final RouteSearch search;
        private final Vec3 goal;
        private long asked;

        private Search(RouteSearch search, Vec3 goal) {
            this.search = search;
            this.goal = goal;
            asked = facility.now();
        }

        public State state() {
            asked = facility.now();
            return search.state();
        }

        public Route route() {
            return search.route();
        }

        public Vec3 goal() {
            return goal;
        }
    }

    private final Facility facility;
    private final List<Search> open = new ArrayList<>();
    private final Map<UUID, Traveling> travellers = new HashMap<>();

    /** Since is in real milliseconds, because loading land does not care how fast the game runs. */
    private record Traveling(Entity who, int age, long since) {
        /** Whoever moves on asks again soon. One that stands still, or is unloaded by now, has to be fetched. */
        private boolean isOver(long now) {
            return who.getRemovalReason() != null && who.getRemovalReason().shouldDestroy() || who.tickCount > age + ASKS_WITHIN || now - since > FETCHED_FOR;
        }
    }

    WayFinder(Facility facility) {
        this.facility = facility;
    }

    /** @param reach how far beside the goal is close enough, in blocks. More than 0 also allows lower ground there */
    public Search find(Entity who, Vec3 to, int reach) {
        return find(who, to, reach, LIMIT);
    }

    /** @param limit how many places to look at before it gives up */
    Search find(Entity who, Vec3 to, int reach, int limit) {
        ServerLevel level = (ServerLevel) who.level();
        boolean robot = who instanceof SecurityRobot;
        Traveller body = DomeRoutes.sizeOf(who);
        int size = Math.max(1, Mth.ceil(body.width() - 0.05));
        int tall = Math.max(2, Mth.ceil(body.height() - 0.05));
        World world = new World(level, !robot);
        Vec3 from = who.isNoGravity() ? ground(level, who.position()) : who.position();
        Vec3 goal = who.isNoGravity() ? ground(level, to) : to;
        Search search = new Search(new RouteSearch(world, lifts(level, body), from, goal, size, tall, limit, reach, !(who instanceof TransporterEntity || who instanceof VehicleEntity)), to);
        open.add(search);
        return search;
    }

    /** Keeps the land around somebody on a long way awake, or it would stop as soon as no person is near. */
    public void accompany(Entity who) {
        if (who.level() instanceof ServerLevel level) {
            travellers.put(who.getUUID(), new Traveling(who, who.tickCount, Util.getMillis()));
            wake(level, who.blockPosition());
        }
    }

    /** If the land ahead loads slowly, the traveller stands still and cannot ask for it any more. So this goes on for a while. */
    private void accompanyAll() {
        long now = Util.getMillis();
        travellers.values().removeIf(travelling -> travelling.isOver(now));
        for (Traveling travelling : travellers.values()) {
            if (travelling.who.level() instanceof ServerLevel level) {
                wake(level, travelling.who.blockPosition());
            }
        }
    }

    /** Loads one block, and what is in it, for some seconds. Nothing there moves. */
    public void keep(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(LOOKING, chunk, 1, chunk);
    }

    /** Wakes the land around a place for a few seconds, robots there included. */
    void wake(ServerLevel level, BlockPos pos) {
        ChunkPos chunk = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(TRAVELLING, chunk, 3, chunk);
    }

    void tick(long now) {
        if (now % ACCOMPANY_INTERVAL == 0) {
            accompanyAll();
        }
        open.removeIf(search -> search.search.state() != State.SEARCHING || now - search.asked > FORGET);
        int count = Math.min(AT_A_TIME, open.size());
        for (int i = 0; i < count; i++) {
            open.get(i).search.work(WORK / count);
        }
    }

    private static Vec3 ground(ServerLevel level, Vec3 place) {
        BlockPos at = BlockPos.containing(place);
        for (int down = 0; down <= HOVER; down++) {
            BlockPos pos = at.below(down);
            if (!level.isLoaded(pos)) {
                break;
            }
            if (!level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).isEmpty()) {
                return new Vec3(place.x, pos.getY(), place.z);
            }
        }
        return place;
    }

    // --- Elevators ---

    private List<Lift> lifts(ServerLevel level, Traveller body) {
        List<Lift> lifts = new ArrayList<>();
        for (ElevatorRecord elevator : facility.data().elevators()) {
            BlockArea car = elevator.car();
            if (!car.isIn(level)) {
                continue;
            }
            boolean usable = Elevators.fits(body, car) && facility.power().isOn(elevator);
            int[] floors = usable ? facility.elevators().floors(elevator).stream().mapToInt(floor -> floor.pos().getY() + 1).toArray() : new int[0];
            boolean known = car.sizeY() > 1 && elevator.moving().isEmpty() && level.isLoaded(car.min()) && level.isLoaded(car.max());
            lifts.add(new Lift(elevator.id(), car.min().getX(), car.min().getZ(), car.max().getX(), car.max().getZ(), floors, known
                    ? (x, z) -> isSolid(level, new BlockPos(x, car.min().getY() + 1, z)) || isSolid(level, new BlockPos(x, car.min().getY() + 2, z)) : Lift.Walls.NONE));
        }
        return lifts;
    }

    private static boolean isSolid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    // --- The world ---

    private final class World implements Terrain {
        private final ServerLevel level;
        /** Doors for people do not open for dinosaurs. */
        private final boolean gatesOnly;
        private final Map<Long, LevelChunk> chunks = new HashMap<>();
        private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        private final int minX;
        private final int minZ;
        private final int maxX;
        private final int maxZ;
        private int loaded;

        World(ServerLevel level, boolean gatesOnly) {
            this.level = level;
            this.gatesOnly = gatesOnly;
            int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            String dimension = level.dimension().location().toString();
            facility.data().doors().stream().filter(door -> door.area().isIn(level)).forEach(door -> {
                include(box, door.area().min());
                include(box, door.area().max());
            });
            facility.data().devices().stream().filter(device -> device.isIn(level)).forEach(device -> include(box, device.pos()));
            facility.data().areas().stream().filter(area -> area.dimension().equals(dimension)).forEach(area -> {
                include(box, new BlockPos(area.minX(), 0, area.minZ()));
                include(box, new BlockPos(area.maxX(), 0, area.maxZ()));
            });
            boolean empty = box[0] > box[2];
            minX = empty ? 0 : box[0] - ESTATE >> 4;
            minZ = empty ? 0 : box[1] - ESTATE >> 4;
            maxX = empty ? -1 : box[2] + ESTATE >> 4;
            maxZ = empty ? -1 : box[3] + ESTATE >> 4;
        }

        private static void include(int[] box, BlockPos pos) {
            box[0] = Math.min(box[0], pos.getX());
            box[1] = Math.min(box[1], pos.getZ());
            box[2] = Math.max(box[2], pos.getX());
            box[3] = Math.max(box[3], pos.getZ());
        }

        @Override
        public boolean isReady(int x, int z) {
            int cx = x >> 4;
            int cz = z >> 4;
            if (chunk(cx, cz) != null || cx < minX || cz < minZ || cx > maxX || cz > maxZ) {
                return true;
            }
            ChunkPos pos = new ChunkPos(cx, cz);
            if (!waiting.containsKey(pos.toLong())) {
                if (loaded >= MOST_CHUNKS) {
                    return true;
                }
                loaded++;
            }
            long now = facility.now();
            if (waiting.getOrDefault(pos.toLong(), Long.MIN_VALUE) + 100 < now || !waiting.containsKey(pos.toLong())) {
                waiting.put(pos.toLong(), now);
                level.getChunkSource().addRegionTicket(LOOKING, pos, 0, pos);
            }
            return false;
        }

        private final Map<Long, Long> waiting = new HashMap<>();

        /** Remembered only while it is loaded, and what was seen of it is kept by the search. */
        private LevelChunk chunk(int cx, int cz) {
            long key = ChunkPos.asLong(cx, cz);
            LevelChunk known = chunks.get(key);
            if (known == null) {
                known = level.getChunkSource().getChunkNow(cx, cz);
                if (known != null) {
                    chunks.put(key, known);
                }
            }
            return known;
        }

        @Override
        public byte kind(int x, int y, int z) {
            if (level.isOutsideBuildHeight(y)) {
                return y < level.getMinBuildHeight() ? FLOOR : OPEN;
            }
            LevelChunk chunk = chunk(x >> 4, z >> 4);
            if (chunk == null) {
                return UNKNOWN;
            }
            BlockState state = chunk.getBlockState(at.set(x, y, z));
            if (state.isAir()) {
                return OPEN;
            }
            if (state.getBlock() instanceof DoorBlock door) {
                DoorPhase phase = state.getValue(DoorBlock.PHASE);
                boolean opens = phase == DoorPhase.OPEN || phase == DoorPhase.CLOSED;
                return opens && !(gatesOnly && door.kind() == DoorKind.DOOR) ? OPEN : WALL;
            }
            if ((state.is(BlockTags.DOORS) || state.is(BlockTags.TRAPDOORS) || state.getBlock() instanceof FenceGateBlock) && state.hasProperty(BlockStateProperties.OPEN)) {
                return state.getValue(BlockStateProperties.OPEN) && !state.is(BlockTags.TRAPDOORS) ? OPEN : state.is(BlockTags.TRAPDOORS) ? FLOOR : WALL;
            }
            if (state.is(Blocks.CACTUS) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.MAGMA_BLOCK) || state.is(BlockTags.FIRE) || CampfireBlock.isLitCampfire(state)) {
                return WALL;
            }
            FluidState fluid = state.getFluidState();
            if (fluid.is(FluidTags.LAVA)) {
                return WALL;
            }
            VoxelShape shape = state.getCollisionShape(chunk, at);
            if (shape.isEmpty()) {
                return fluid.isEmpty() ? OPEN : WATER;
            }
            double top = shape.max(Direction.Axis.Y);
            return top <= THIN ? OPEN : top > 1.01 ? WALL : FLOOR;
        }

        @Override
        public boolean isOutdoors(int x, int y, int z) {
            LevelChunk chunk = chunk(x >> 4, z >> 4);
            return chunk != null && chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) < y;
        }
    }
}
