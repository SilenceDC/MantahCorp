package com.silencedc.mantahcorp.infrastructure;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilityEvents;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.robot.TransporterEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Comparator;

/** A hatch in the floor with room for four folded robots. Use: the nearest one goes in. Sneak and use: all come out. */
public class StorageBayBlock extends Block implements EntityBlock {
    public static final int ROOM = 4;
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final IntegerProperty STORED = IntegerProperty.create("stored", 0, ROOM);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 3, 16);
    private static final double REACH = 5;

    public StorageBayBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STORED, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STORED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageBayBlockEntity(pos, state);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!level.isClientSide && !oldState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> facility.devices().add(DeviceRecord.Type.STORAGE, level, pos, ""));
        }
    }

    /** Whoever is inside has to get out first. */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (level instanceof ServerLevel serverLevel && !newState.is(this)) {
            FacilityEvents.running().ifPresent(facility -> {
                facility.storage().deployAll(serverLevel, pos);
                facility.devices().remove(level, pos);
            });
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
            Facility facility = FacilityEvents.facility();
            if (!facility.accessOf(serverPlayer).allows(AccessLevel.STAFF)) {
                ControlTool.tell(serverPlayer, "denied");
            } else if (player.isSecondaryUseActive()) {
                tell(player, "deployed", facility.storage().deployAll(serverLevel, pos));
            } else {
                String answer = level.getEntitiesOfClass(SecurityRobot.class, new AABB(pos).inflate(REACH), robot -> robot.isAlive() && !(robot instanceof TransporterEntity)).stream()
                        .min(Comparator.comparingDouble(robot -> robot.distanceToSqr(pos.getCenter())))
                        .map(robot -> facility.storage().store(serverLevel, pos, robot)).orElse("nobody");
                tell(player, answer, level.getBlockState(pos).getValue(STORED));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static void tell(Player player, String key, int count) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.storage." + key, count, ROOM), true);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
