package com.silencedc.mantahcorp.medical;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A surgical lamp under a ceiling. */
public class CeilingLampBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(1, 6, 1, 15, 16, 15);

    public CeilingLampBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
