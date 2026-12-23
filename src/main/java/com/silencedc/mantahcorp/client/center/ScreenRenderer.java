package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.center.ScreenBlock;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

/** Draws one picture across a whole wall of monitors. The case behind it is the blocks' own model. */
public final class ScreenRenderer implements BlockEntityRenderer<ScreenBlockEntity> {
    /** Just in front of the blocks, which end 3/16 from the wall. */
    private static final float DEPTH = 3.1F / 16;
    static final float RIM = 0.7F / 16;

    @Override
    public void render(ScreenBlockEntity screen, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        // Clients keep what a corner knew after another block became the corner.
        if (screen.getLevel() == null || !screen.getBlockState().getValue(ScreenBlock.CORNER)) {
            return;
        }
        ResourceLocation picture = screen.isPowered() ? WallScreens.picture(screen) : null;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-screen.facing().toYRot()));
        // Now x goes to the right for somebody who looks at the screen, from the left edge of the lowest corner.
        pose.translate(-0.5, 0, -0.5 + DEPTH);
        float right = screen.width() - RIM;
        float top = screen.height() - RIM;
        PoseStack.Pose p = pose.last();
        if (picture == null) {
            VertexConsumer dark = buffers.getBuffer(RenderType.debugQuads());
            dark.addVertex(p, RIM, top, 0).setColor(0xFF0B0E11);
            dark.addVertex(p, RIM, RIM, 0).setColor(0xFF0B0E11);
            dark.addVertex(p, right, RIM, 0).setColor(0xFF0B0E11);
            dark.addVertex(p, right, top, 0).setColor(0xFF0B0E11);
        } else {
            VertexConsumer lit = buffers.getBuffer(RenderType.text(picture));
            corner(lit, p, RIM, top, 0, 1);
            corner(lit, p, RIM, RIM, 0, 0);
            corner(lit, p, right, RIM, 1, 0);
            corner(lit, p, right, top, 1, 1);
        }
        pose.popPose();
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0).setColor(-1).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public AABB getRenderBoundingBox(ScreenBlockEntity screen) {
        BlockPos corner = screen.getBlockPos();
        return AABB.encapsulatingFullBlocks(corner, corner.relative(ScreenBlock.right(screen.facing()), screen.width() - 1).above(screen.height() - 1));
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
