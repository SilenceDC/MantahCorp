package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.CameraBlock;
import com.silencedc.mantahcorp.center.CameraBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The head of a security camera, which turns to where it looks. Its bracket is the block's own model. */
public final class CameraRenderer implements BlockEntityRenderer<CameraBlockEntity> {
    public static final ModelResourceLocation HEAD = ModelResourceLocation.standalone(MantahCorp.id("block/security_camera_head"));

    private final BlockRenderDispatcher blocks;

    public CameraRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(CameraBlockEntity camera, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (camera.getLevel() == null || LiveFeeds.isLookingFrom(camera.getBlockPos())) {
            return;
        }
        camera.show(camera.getLevel().getGameTime());
        Direction mount = camera.getBlockState().getValue(CameraBlock.FACING);
        pose.pushPose();
        pose.translate(0.5 - mount.getStepX() * 0.1, mount == Direction.DOWN ? 0.45 : 0.5, 0.5 - mount.getStepZ() * 0.1);
        // The model looks north, which is a yaw of 180 degrees.
        pose.mulPose(Axis.YP.rotationDegrees(180 - camera.shownYaw()));
        pose.mulPose(Axis.XP.rotationDegrees(-camera.shownPitch()));
        pose.translate(-0.5, -0.5, -0.5);
        blocks.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()), camera.getBlockState(),
                Minecraft.getInstance().getModelManager().getModel(HEAD), 1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.solid());
        pose.popPose();
    }
}
