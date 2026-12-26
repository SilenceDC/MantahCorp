package com.silencedc.mantahcorp.dome;

import com.silencedc.mantahcorp.dome.DomeShape.Entrance;
import com.silencedc.mantahcorp.registry.ModBlocks;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Builds or removes one dome, a layer at a time and a limited number of blocks per tick. A layer that was
 * interrupted is simply done again, so only its number has to be saved.
 *
 * <p>It never touches anything people built. Only what grew or lay there by nature makes way, and
 * anything else becomes part of the wall.
 */
public final class DomeBuilder {
    private static final int CHANGES_PER_TICK = 160;
    /** Looking at a block costs much less than changing it. */
    private static final int LOOKS_PER_TICK = 5000;
    /** How far the wall goes down where the ground is lower than the floor. */
    static final int FOUNDATION = 24;
    /** Ground cleared in front of the outer doors. */
    private static final int APPROACH = 3;
    private static final int LARGEST_TREE = 1200;
    /** Clients see it, but plants and water beside it do not react yet. */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private enum Work { DIG, DRY, SHELL, FOUNDATION, ENTRANCES, DONE }

    private final ServerLevel level;
    private final DomeRecord dome;
    private final DomeShape shape;
    private final BlockPos center;
    private final boolean removing;
    private final boolean refitting;
    private final LongArrayList cells = new LongArrayList();
    private int step;
    private int loadedStep = -1;
    private int next;
    private int changes;

    public DomeBuilder(ServerLevel level, DomeRecord dome) {
        this.level = level;
        this.dome = dome;
        this.shape = dome.shape();
        this.center = dome.center();
        this.removing = dome.stage() == DomeRecord.Stage.REMOVING;
        this.refitting = dome.stage() == DomeRecord.Stage.REFITTING;
        this.step = dome.step();
    }

    public int step() {
        return step;
    }

    public static int steps(DomeRecord dome) {
        return (dome.dig() && dome.stage() == DomeRecord.Stage.BUILDING ? 2 * layersToDig(dome.shape()) : 0) + dome.shape().height() + 3;
    }

    /** How high the shell stands at the moment, for whoever watches the work. */
    public static int builtHeight(DomeRecord dome) {
        int height = dome.shape().height();
        return switch (dome.stage()) {
            case BUILDING -> Math.min(height, dome.step() - (dome.dig() ? 2 * layersToDig(dome.shape()) : 0)) - 1;
            case REMOVING -> height + 1 - Math.max(0, dome.step());
            default -> height + 1;
        };
    }

    /** False while a part of the dome is not loaded. Chunks are never loaded for it. */
    public boolean tick() {
        changes = 0;
        int looks = 0;
        while (!isDone() && changes < CHANGES_PER_TICK && looks < LOOKS_PER_TICK) {
            if (loadedStep != step) {
                cells.clear();
                next = 0;
                collect();
                loadedStep = step;
                looks += 500;
            }
            while (next < cells.size() && changes < CHANGES_PER_TICK && looks < LOOKS_PER_TICK) {
                BlockPos pos = BlockPos.of(cells.getLong(next)).offset(center);
                if (!level.isLoaded(pos)) {
                    return false;
                }
                work(pos, pos.subtract(center));
                looks++;
                next++;
            }
            if (next >= cells.size()) {
                if (workAt(step) == Work.ENTRANCES && !entrances()) {
                    return false;
                }
                step++;
            }
        }
        return true;
    }

    public boolean isDone() {
        return workAt(step) == Work.DONE;
    }

    private int digging() {
        return dome.dig() && !removing && !refitting ? 2 * layersToDig(shape) : 0;
    }

    private static int layersToDig(DomeShape shape) {
        return shape.height() + DomeShape.GAP + 2;
    }

    private Work workAt(int step) {
        int after = step - digging();
        if (after < 0) {
            return step < layersToDig(shape) ? Work.DIG : Work.DRY;
        }
        if (refitting) {
            return after <= shape.height() ? Work.SHELL : after == shape.height() + 1 ? Work.FOUNDATION : Work.DONE;
        }
        // Taken down in the opposite order, so the entrances go first.
        if (removing) {
            return after == 0 ? Work.ENTRANCES : after <= shape.height() + 1 ? Work.SHELL : after == shape.height() + 2 ? Work.FOUNDATION : Work.DONE;
        }
        return after <= shape.height() ? Work.SHELL : after == shape.height() + 1 ? Work.FOUNDATION : after == shape.height() + 2 ? Work.ENTRANCES : Work.DONE;
    }

    /** Finds the blocks of the current layer, counted from the middle of the floor. */
    private void collect() {
        int after = step - digging();
        switch (workAt(step)) {
            case DIG, DRY -> {
                int y = layersToDig(shape) - 1 - step % layersToDig(shape); // From the top, so nothing falls on what is already empty.
                int reach = shape.radius() + DomeShape.GAP + 2;
                for (int x = -reach; x <= reach; x++) {
                    for (int z = -reach; z <= reach; z++) {
                        if (isRoom(x, y, z) || isAroundRoom(x, y, z)) {
                            cells.add(BlockPos.asLong(x, y, z));
                        }
                    }
                }
            }
            case SHELL -> {
                int y = removing ? shape.height() + 1 - after : after;
                shell(y);
            }
            case FOUNDATION -> shell(0);
            default -> { }
        }
    }

    private boolean isRoom(int x, int y, int z) {
        return shape.contains(x, y, z, DomeShape.GAP);
    }

    /** Touches the room, from the side or from above. */
    private boolean isAroundRoom(int x, int y, int z) {
        return isRoom(x + 1, y, z) || isRoom(x - 1, y, z) || isRoom(x, y, z + 1) || isRoom(x, y, z - 1) || isRoom(x, y - 1, z);
    }

    private void shell(int y) {
        int reach = (int) Math.ceil(shape.edge(y));
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                if (shape.isShell(x, y, z)) {
                    cells.add(BlockPos.asLong(x, y, z));
                }
            }
        }
    }

    private void work(BlockPos pos, BlockPos in) {
        switch (workAt(step)) {
            case DIG -> dig(pos, in);
            case DRY -> {
                // Water that was flowing when its source disappeared.
                if (!level.getFluidState(pos).isEmpty()) {
                    set(pos, (isRoom(in.getX(), in.getY(), in.getZ()) ? Blocks.AIR : Blocks.STONE).defaultBlockState());
                }
            }
            case SHELL -> {
                if (removing) {
                    takeAway(pos);
                } else {
                    place(pos, material(shape.isRib(in.getX(), in.getY(), in.getZ())), dome.dig());
                }
            }
            case FOUNDATION -> {
                for (int down = 1; down <= FOUNDATION; down++) {
                    BlockPos below = pos.below(down);
                    if (removing ? !takeAway(below) : !place(below, material(true), false)) {
                        break;
                    }
                }
            }
            default -> { }
        }
    }

    private BlockState material(boolean rib) {
        if (dome.net()) {
            return rib ? ModBlocks.DOME_FRAME.get().defaultBlockState() : ModBlocks.AVIARY_NET.get().defaultBlockState();
        }
        return rib && dome.supports() ? ModBlocks.DOME_FRAME.get().defaultBlockState()
                : ModBlocks.DOME_GLASS.get().defaultBlockState().setValue(DomeGlassBlock.CLEAR, true);
    }

    private void dig(BlockPos pos, BlockPos in) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return;
        }
        if (!isRoom(in.getX(), in.getY(), in.getZ())) {
            // The layer around the hole only has to hold back what would flow or fall in.
            if (!state.getFluidState().isEmpty() || state.getBlock() instanceof FallingBlock) {
                set(pos, Blocks.STONE.defaultBlockState());
            }
        } else if (isNatural(state) || !state.getFluidState().isEmpty()) {
            set(pos, Blocks.AIR.defaultBlockState());
        }
    }

    /** Puts a block of the dome where nature lets it. In solid ground only if told to. True if it stands there now. */
    private boolean place(BlockPos pos, BlockState wanted, boolean inGround) {
        BlockState state = level.getBlockState(pos);
        if (state.is(wanted.getBlock())) {
            return true;
        }
        if (refitting && !isOurs(state)) {
            return false; // The way through a tunnel stays free.
        }
        if (state.is(BlockTags.LOGS) || state.getBlock() instanceof LeavesBlock leaves && !state.getValue(LeavesBlock.PERSISTENT)) {
            fell(pos);
            state = level.getBlockState(pos);
        }
        boolean free = state.isAir() || state.canBeReplaced() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || isPlant(state) || isOurs(state);
        if (!free && !(inGround && isNatural(state))) {
            return false;
        }
        set(pos, wanted);
        return true;
    }

    private boolean takeAway(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (isOurs(state)) {
            set(pos, Blocks.AIR.defaultBlockState());
            return true;
        }
        return false;
    }

    private void set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, QUIETLY);
        changes++;
    }

    private static boolean isPlant(BlockState state) {
        return state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.REPLACEABLE_BY_TREES)
                || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE) || state.is(Blocks.BAMBOO) || state.is(Blocks.PUMPKIN) || state.is(Blocks.MELON)
                || state.is(Blocks.RED_MUSHROOM_BLOCK) || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.COCOA);
    }

    /** True for ground, rock and plants, false for anything somebody may have built. */
    static boolean isNatural(BlockState state) {
        return !state.hasBlockEntity() && (state.canBeReplaced() || isPlant(state) || state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER)
                || state.is(BlockTags.TERRACOTTA) || state.is(BlockTags.ICE) || state.is(BlockTags.SNOW) || state.is(Tags.Blocks.ORES)
                || state.is(Tags.Blocks.GRAVELS) || state.is(Tags.Blocks.SANDSTONE_BLOCKS) || state.is(Blocks.CLAY) || state.is(Blocks.CALCITE)
                || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.DRIPSTONE_BLOCK) || state.is(Blocks.POINTED_DRIPSTONE)
                || state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.END_STONE));
    }

    // --- Trees ---

    /** Removes a whole tree, because half of one would hang in the air on both sides of the glass. */
    private void fell(BlockPos start) {
        LongOpenHashSet logs = new LongOpenHashSet();
        Deque<BlockPos> open = new ArrayDeque<>();
        BlockPos trunk = trunk(start);
        if (trunk == null) {
            return;
        }
        open.add(trunk);
        logs.add(trunk.asLong());
        while (!open.isEmpty() && logs.size() < LARGEST_TREE) {
            BlockPos at = open.poll();
            for (BlockPos beside : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (level.isLoaded(beside) && level.getBlockState(beside).is(BlockTags.LOGS) && logs.add(beside.asLong())) {
                    open.add(beside.immutable());
                }
            }
        }
        // Leaves count their distance to the nearest log, so following the numbers upward stays on this tree.
        LongOpenHashSet leaves = new LongOpenHashSet();
        logs.forEach(log -> open.add(BlockPos.of(log)));
        while (!open.isEmpty() && leaves.size() < LARGEST_TREE * 2) {
            BlockPos at = open.poll();
            int distance = logs.contains(at.asLong()) ? 0 : level.getBlockState(at).getValue(LeavesBlock.DISTANCE);
            for (Direction direction : Direction.values()) {
                BlockPos beside = at.relative(direction);
                if (level.isLoaded(beside) && isLeaf(level.getBlockState(beside), distance + 1) && leaves.add(beside.asLong())) {
                    open.add(beside);
                }
            }
        }
        logs.forEach(log -> set(BlockPos.of(log), Blocks.AIR.defaultBlockState()));
        leaves.forEach(leaf -> set(BlockPos.of(leaf), Blocks.AIR.defaultBlockState()));
    }

    /** From a leaf to the log it hangs on, or null if it hangs on none. */
    private BlockPos trunk(BlockPos start) {
        BlockPos at = start;
        for (int i = 0; i < LeavesBlock.DECAY_DISTANCE + 1; i++) {
            BlockState state = level.getBlockState(at);
            if (state.is(BlockTags.LOGS)) {
                return at;
            }
            if (!(state.getBlock() instanceof LeavesBlock)) {
                return null;
            }
            int distance = state.getValue(LeavesBlock.DISTANCE);
            BlockPos closer = null;
            for (Direction direction : Direction.values()) {
                BlockPos beside = at.relative(direction);
                BlockState other = level.getBlockState(beside);
                if (other.is(BlockTags.LOGS) || isLeaf(other, distance - 1)) {
                    closer = beside;
                    break;
                }
            }
            if (closer == null) {
                return null;
            }
            at = closer;
        }
        return null;
    }

    private static boolean isLeaf(BlockState state, int distance) {
        return state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.DISTANCE) == distance;
    }

    // --- Entrances ---

    /** All tunnels at once, because a door has to be complete. False if a part is not loaded. */
    private boolean entrances() {
        for (Entrance entrance : dome.tunnels()) {
            for (int end : new int[]{entrance.mouth(), entrance.to() + APPROACH}) {
                for (int across : new int[]{-entrance.half() - 1, entrance.half() + 1}) {
                    if (!level.isLoaded(center.offset(entrance.at(end, across, 0)))) {
                        return false;
                    }
                }
            }
        }
        dome.tunnels().forEach(removing ? this::removeTunnel : this::buildTunnel);
        return true;
    }

    private void buildTunnel(Entrance e) {
        BlockState wall = ModBlocks.BUILDING_BLOCKS.get(0).get().defaultBlockState();
        BlockState banded = ModBlocks.BUILDING_BLOCKS.get(1).get().defaultBlockState();
        BlockState floor = ModBlocks.BUILDING_BLOCKS.get(3).get().defaultBlockState();
        BlockState hazard = ModBlocks.BUILDING_BLOCKS.get(4).get().defaultBlockState();
        BlockState lamp = ModBlocks.BUILDING_BLOCKS.get(5).get().defaultBlockState();
        BlockState door = (e.gate() ? ModBlocks.CONTAINMENT_GATE : ModBlocks.SECURITY_DOOR).get().defaultBlockState();
        for (int along = e.mouth(); along <= e.to() + APPROACH; along++) {
            boolean outside = along > e.to();
            boolean niche = along < e.from();
            boolean doorway = along == e.from() || along == e.to();
            for (int across = -e.half() - 1; across <= e.half() + 1; across++) {
                boolean side = Math.abs(across) > e.half();
                for (int up = -1; up <= e.height(); up++) {
                    BlockPos in = e.at(along, across, up);
                    BlockPos pos = center.offset(in);
                    BlockState wanted;
                    // The niche is cut into the wall, and gets walls of its own only behind it.
                    boolean wallHere = side || up == e.height();
                    if (niche && (up >= 0 ? wallHere && shape.contains(in.getX(), in.getY(), in.getZ()) : isSolid(pos))) {
                        continue;
                    }
                    if (outside) {
                        if (side || up < 0 || up >= e.height()) {
                            continue;
                        }
                        wanted = Blocks.AIR.defaultBlockState();
                    } else if (up < 0) {
                        wanted = doorway ? hazard : floor;
                    } else if (up == e.height()) {
                        wanted = !doorway && !niche && Math.abs(across) == e.half() - 1 && (along - e.from()) % 3 == 1 ? lamp : wall;
                    } else if (side) {
                        wanted = up == e.height() / 2 ? banded : wall;
                    } else {
                        wanted = doorway ? door : Blocks.AIR.defaultBlockState();
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state != wanted && (isNatural(state) || isOurs(state) || !state.getFluidState().isEmpty())) {
                        level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }

    private boolean isSolid(BlockPos pos) {
        return level.getBlockState(pos).isCollisionShapeFullBlock(level, pos);
    }

    private static boolean isOurs(BlockState state) {
        return state.is(ModBlocks.DOME_FRAME.get()) || state.is(ModBlocks.DOME_GLASS.get()) || state.is(ModBlocks.AVIARY_NET.get());
    }

    private void removeTunnel(Entrance e) {
        for (int along = e.mouth(); along <= e.to() + 1; along++) {
            for (int across = -e.half() - 1; across <= e.half() + 1; across++) {
                for (int up = -1; up <= e.height(); up++) {
                    BlockPos pos = center.offset(e.at(along, across, up));
                    BlockState state = level.getBlockState(pos);
                    if (state.is(ModBlocks.SECURITY_DOOR.get()) || state.is(ModBlocks.CONTAINMENT_GATE.get()) || state.is(ModBlocks.CONTROL_PANEL.get())
                            || ModBlocks.BUILDING_BLOCKS.stream().anyMatch(block -> state.is(block.get()))) {
                        level.setBlock(pos, (up < 0 ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
                    }
                }
            }
        }
    }
}
