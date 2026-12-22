package com.silencedc.mantahcorp.client.infrastructure;

import com.mojang.blaze3d.vertex.PoseStack;
import com.silencedc.mantahcorp.infrastructure.CarBlocks;
import com.silencedc.mantahcorp.infrastructure.ElevatorCarEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.RenderTypeHelper;
import net.neoforged.neoforge.client.model.data.ModelData;

/** Draws the blocks of a moving car just as they look when they stand still. */
public final class ElevatorCarRenderer extends EntityRenderer<ElevatorCarEntity> {
    private final BlockRenderDispatcher dispatcher;

    public ElevatorCarRenderer(EntityRendererProvider.Context context) {
        super(context);
        dispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(ElevatorCarEntity car, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        CarBlocks blocks = car.blocks();
        BlockPos corner = BlockPos.containing(car.getX() - blocks.sizeX() / 2.0 + 0.25, car.getY() + 0.5, car.getZ() - blocks.sizeZ() / 2.0 + 0.25);
        CarView view = new CarView(car.level(), blocks, corner);
        RandomSource random = RandomSource.create();
        pose.pushPose();
        pose.translate(-blocks.sizeX() / 2.0, 0, -blocks.sizeZ() / 2.0);
        for (BlockPos at : BlockPos.betweenClosed(0, 0, 0, blocks.sizeX() - 1, blocks.sizeY() - 1, blocks.sizeZ() - 1)) {
            BlockState state = blocks.at(at.getX(), at.getY(), at.getZ());
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            BlockPos pos = corner.offset(at);
            var model = dispatcher.getBlockModel(state);
            pose.pushPose();
            pose.translate(at.getX(), at.getY(), at.getZ());
            for (var renderType : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                dispatcher.getModelRenderer().tesselateBlock(view, model, state, pos, pose,
                        buffers.getBuffer(RenderTypeHelper.getMovingBlockRenderType(renderType)), true, random, state.getSeed(pos),
                        OverlayTexture.NO_OVERLAY, ModelData.EMPTY, renderType);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ElevatorCarEntity car) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    /** The world as the car's blocks see it: each other, and the light of the shaft. */
    private record CarView(Level level, CarBlocks blocks, BlockPos corner) implements BlockAndTintGetter {
        @Override
        public BlockState getBlockState(BlockPos pos) {
            return blocks.at(pos.getX() - corner.getX(), pos.getY() - corner.getY(), pos.getZ() - corner.getZ());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public float getShade(Direction direction, boolean shade) {
            return level.getShade(direction, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return level.getBlockTint(pos, resolver);
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }
}
