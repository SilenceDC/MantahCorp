package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * One block of a door or gate. People fill an opening with them and connect them; from then on the
 * block in the lowest corner draws the whole door, and {@link Doors} decides when it opens.
 */
public class DoorBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    public static final EnumProperty<DoorPhase> PHASE = EnumProperty.create("phase", DoorPhase.class);
    public static final BooleanProperty CORNER = BooleanProperty.create("corner");
    private static final VoxelShape ALONG_X = Block.box(0, 0, 4, 16, 16, 12);
    private static final VoxelShape ALONG_Z = Block.box(4, 0, 0, 12, 16, 16);

    private static final VoxelShape RAIL_X = Block.box(0, 0, 6, 16, 1, 10);
    private static final VoxelShape RAIL_Z = Block.box(6, 0, 0, 10, 1, 16);

    private final DoorKind kind;

    public DoorBlock(DoorKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(PHASE, DoorPhase.LOOSE).setValue(CORNER, false));
    }

    public DoorKind kind() {
        return kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, PHASE, CORNER);
    }

    /** The axis is the way the door is wide. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (state.getValue(PHASE) == DoorPhase.OPEN) {
            // The rail on the floor stays, so a barrier that is down can still be found and broken.
            return kind != DoorKind.BARRIER || level.getBlockState(pos.below()).is(this) ? Shapes.empty() : state.getValue(AXIS) == Direction.Axis.X ? RAIL_X : RAIL_Z;
        }
        return state.getValue(AXIS) == Direction.Axis.X ? ALONG_X : ALONG_Z;
    }

    /** A full block, so nothing squeezes past a door in a thicker wall. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PHASE) == DoorPhase.OPEN ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(PHASE) == DoorPhase.LOOSE ? RenderShape.MODEL : RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(PHASE) == DoorPhase.OPEN;
    }

    /**
     * Robots plan ways through closed doors, because those open for them. Animals and dinosaurs must
     * not even try. No path type says that, so this borrows one that only robots are told to accept.
     */
    @Nullable
    @Override
    public PathType getBlockPathType(BlockState state, BlockGetter level, BlockPos pos, @Nullable Mob mob) {
        return state.getValue(PHASE) == DoorPhase.CLOSED ? PathType.UNPASSABLE_RAIL : null;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !newState.is(this) && state.getValue(PHASE) != DoorPhase.LOOSE) {
            FacilityEvents.running().ifPresent(facility -> facility.doors().broken(level, pos));
        }
    }

    /** Hidden doors of a dome open when they are touched. The others notice people by themselves. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(PHASE) == DoorPhase.LOOSE) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            Facility facility = FacilityEvents.facility();
            facility.doors().at(level, pos).flatMap(door -> facility.doors().touch(serverPlayer, door.id())).ifPresent(answer -> {
                if (!answer.equals("opening")) {
                    player.displayClientMessage(Component.translatable("message.mantahcorp.door." + answer, ""), true);
                }
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A name tag names the whole door. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.NAME_TAG) || !stack.has(DataComponents.CUSTOM_NAME)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer serverPlayer && FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
            Facility facility = FacilityEvents.facility();
            facility.doors().at(level, pos).ifPresent(door -> facility.doors().rename(door.id(), stack.getHoverName().getString()));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        return turned ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(CORNER) ? new DoorBlockEntity(pos, state) : null;
    }

    @Nullable
    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide && type == ModBlocks.DOOR_ENTITY.get()
                ? (BlockEntityTicker<T>) (BlockEntityTicker<DoorBlockEntity>) (l, pos, s, door) -> door.animate() : null;
    }
}
