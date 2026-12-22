package com.silencedc.mantahcorp.dome;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * The glass of a dome. In a finished dome the single blocks are not drawn at all: from inside they would
 * draw a grid across the sky, and from outside the whole dome has one shine.
 */
public class DomeGlassBlock extends TransparentBlock {
    public static final BooleanProperty CLEAR = BooleanProperty.create("clear");

    public DomeGlassBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CLEAR, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CLEAR);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(CLEAR) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }
}
