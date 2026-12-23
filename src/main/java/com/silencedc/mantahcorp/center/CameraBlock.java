package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A security camera on a wall or under a ceiling. Clicking turns it, sneaking and clicking tilts it, and a name tag names it. */
public class CameraBlock extends Block implements EntityBlock {
    /** Away from the wall, or down from the ceiling. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    private static final int TURN = 15;

    public CameraBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** Not on a floor. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return face == Direction.UP ? null : defaultBlockState().setValue(FACING, face);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> Block.box(4, 4, 4, 12, 12, 16);
            case SOUTH -> Block.box(4, 4, 0, 12, 12, 12);
            case WEST -> Block.box(4, 4, 4, 16, 12, 12);
            case EAST -> Block.box(0, 4, 4, 12, 12, 12);
            default -> Block.box(4, 4, 4, 12, 16, 12);
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CameraBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (level instanceof ServerLevel serverLevel && !oldState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> facility.cameras().add(serverLevel, pos, state.getValue(FACING)));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!level.isClientSide && !newState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> facility.cameras().remove(level, pos));
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer) {
            Facility facility = FacilityEvents.facility();
            if (!facility.accessOf(serverPlayer).allows(AccessLevel.SECURITY)) {
                ControlTool.tell(serverPlayer, "denied");
                return InteractionResult.CONSUME;
            }
            facility.cameras().at(level, pos).ifPresent(camera -> {
                CameraRecord turned;
                if (player.isSecondaryUseActive()) {
                    turned = camera.turned(camera.yaw(), camera.pitch() + TURN);
                    if (turned.pitch() == camera.pitch()) {
                        turned = camera.turned(camera.yaw(), 0);
                    }
                } else {
                    turned = camera.turned(camera.yaw() + TURN, camera.pitch());
                    if (turned.yaw() == camera.yaw()) {
                        turned = camera.turned(camera.yaw() + 180, camera.pitch()); // To the other end of its way.
                    }
                }
                facility.cameras().put(turned);
                player.displayClientMessage(Component.translatable("message.mantahcorp.center.camera_turned", turned.name(), turned.yaw(), turned.pitch()), true);
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.NAME_TAG) || !stack.has(DataComponents.CUSTOM_NAME)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer serverPlayer && FacilityEvents.facility().accessOf(serverPlayer).allows(AccessLevel.SECURITY)) {
            Facility facility = FacilityEvents.facility();
            facility.cameras().at(level, pos).ifPresent(camera -> facility.cameras().rename(camera.id(), stack.getHoverName().getString()));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }
}
