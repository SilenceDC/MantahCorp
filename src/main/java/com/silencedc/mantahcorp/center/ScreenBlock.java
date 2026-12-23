package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.center.ScreenShape.Rectangle;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A piece of a wall of monitors. Pieces side by side join by themselves to one screen of up to 20 by 20 blocks,
 * as {@link ScreenShape} decides. Only the lowest corner of a screen has a block entity, and that one draws
 * the whole screen.
 */
public class ScreenBlock extends Block implements EntityBlock {
    /** Out of the wall. */
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final BooleanProperty CORNER = BooleanProperty.create("corner");
    private static final int DEPTH = 3;
    /** Pieces that are looked at together. More than one screen of the largest size, side by side. */
    private static final int MOST_PIECES = 2048;

    public ScreenBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(CORNER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CORNER);
    }

    /** On the wall that was clicked, or like the pieces beside it. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState clicked = context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        Direction face = context.getClickedFace();
        Direction facing = clicked.is(this) ? clicked.getValue(FACING) : face.getAxis().isHorizontal() ? face : context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> Block.box(0, 0, 16 - DEPTH, 16, 16, 16);
            case SOUTH -> Block.box(0, 0, 0, 16, 16, DEPTH);
            case WEST -> Block.box(16 - DEPTH, 0, 0, 16, 16, 16);
            default -> Block.box(0, 0, 0, DEPTH, 16, 16);
        };
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(CORNER) ? new ScreenBlockEntity(pos, state) : null;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // Whoever may use it points at it, see WallPointer, and never gets here.
        if (player instanceof ServerPlayer visitor && !FacilityEvents.facility().accessOf(visitor).allows(AccessLevel.STAFF)) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.center.use_console"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // --- Joining ---

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide && !oldState.is(this)) {
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this)) {
            if (state.getValue(CORNER)) {
                FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
            }
            for (Direction side : Direction.values()) {
                if (level.getBlockState(pos.relative(side)).is(this)) {
                    level.scheduleTick(pos.relative(side), this, 1);
                }
            }
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        join(level, pos, state.getValue(FACING));
    }

    /** The way that is to the right for somebody who looks at the screen. */
    public static Direction right(Direction facing) {
        return facing.getCounterClockWise();
    }

    private void join(ServerLevel level, BlockPos start, Direction facing) {
        Direction right = right(facing);
        Set<BlockPos> pieces = new HashSet<>();
        Deque<BlockPos> open = new ArrayDeque<>(List.of(start));
        while (!open.isEmpty() && pieces.size() < MOST_PIECES) {
            BlockPos pos = open.poll();
            if (pieces.contains(pos) || !level.isLoaded(pos) || !belongs(level.getBlockState(pos), facing)) {
                continue;
            }
            pieces.add(pos);
            // A wall that is filled at once asks for every piece, but one answer is enough.
            level.getBlockTicks().clearArea(new BoundingBox(pos));
            open.addAll(List.of(pos.above(), pos.below(), pos.relative(right), pos.relative(right.getOpposite())));
        }
        if (pieces.isEmpty()) {
            return;
        }
        int left = Integer.MAX_VALUE;
        int far = Integer.MIN_VALUE;
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (BlockPos pos : pieces) {
            int along = along(pos, right);
            left = Math.min(left, along);
            far = Math.max(far, along);
            low = Math.min(low, pos.getY());
            high = Math.max(high, pos.getY());
        }
        boolean[][] wall = new boolean[high - low + 1][far - left + 1];
        List<ScreenBlockEntity> before = new ArrayList<>();
        for (BlockPos pos : pieces) {
            wall[pos.getY() - low][along(pos, right) - left] = true;
            if (level.getBlockEntity(pos) instanceof ScreenBlockEntity screen) {
                before.add(screen);
            }
        }
        // The largest new screen goes on with what the largest old one showed.
        ScreenState shown = before.stream().max(Comparator.comparingInt(screen -> screen.width() * screen.height())).map(ScreenBlockEntity::state)
                .orElseGet(() -> ScreenState.fresh(start.getX(), start.getZ()));
        List<Rectangle> screens = ScreenShape.screens(wall);
        Set<BlockPos> corners = new HashSet<>();
        for (Rectangle screen : screens) {
            corners.add(corner(start, right, left + screen.left(), low + screen.bottom()));
        }
        for (BlockPos pos : pieces) {
            if (!corners.contains(pos) && level.getBlockState(pos).getValue(CORNER)) {
                level.setBlock(pos, level.getBlockState(pos).setValue(CORNER, false), Block.UPDATE_CLIENTS);
                level.removeBlockEntity(pos);
                FacilityEvents.running().ifPresent(facility -> facility.devices().remove(level, pos));
            }
        }
        for (Rectangle rectangle : screens) {
            BlockPos pos = corner(start, right, left + rectangle.left(), low + rectangle.bottom());
            BlockState state = level.getBlockState(pos);
            if (!state.getValue(CORNER)) {
                level.setBlock(pos, state.setValue(CORNER, true), Block.UPDATE_CLIENTS);
            }
            FacilityEvents.running().filter(facility -> facility.devices().at(level, pos).isEmpty())
                    .ifPresent(facility -> facility.devices().add(DeviceRecord.Type.SCREEN, level, pos, ""));
            if (level.getBlockEntity(pos) instanceof ScreenBlockEntity screen) {
                screen.become(rectangle.width(), rectangle.height(), rectangle == screens.getFirst() ? shown : before.contains(screen) ? screen.state()
                        : ScreenState.fresh(pos.getX(), pos.getZ()));
            }
        }
    }

    private boolean belongs(BlockState state, Direction facing) {
        return state.is(this) && state.getValue(FACING) == facing;
    }

    private static int along(BlockPos pos, Direction right) {
        return pos.getX() * right.getStepX() + pos.getZ() * right.getStepZ();
    }

    private static BlockPos corner(BlockPos start, Direction right, int along, int y) {
        return start.relative(right, along - along(start, right)).atY(y);
    }
}
