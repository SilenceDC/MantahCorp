package com.silencedc.mantahcorp.client.robot;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.EmpPulseEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** A glowing core with two rings of lightning turning against each other, always facing the viewer. */
public final class EmpPulseRenderer extends EntityRenderer<EmpPulseEntity> {
    private static final ResourceLocation CORE = MantahCorp.id("textures/entity/emp_core.png");
    private static final ResourceLocation ARCS = MantahCorp.id("textures/entity/emp_arcs.png");

    public EmpPulseRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EmpPulseEntity pulse, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = pulse.tickCount + partialTick;
        pose.pushPose();
        pose.translate(0, pulse.getBbHeight() / 2, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float beat = 1 + 0.12F * Mth.sin(age * 2.1F);
        quad(pose, buffers, CORE, 0.75F * beat, 0);
        quad(pose, buffers, ARCS, 1.0F * beat, age * 47);
        quad(pose, buffers, ARCS, 0.75F, -age * 71);
        pose.popPose();
        super.render(pulse, yaw, partialTick, pose, buffers, light);
    }

    private static void quad(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float half, float degrees) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(degrees));
        VertexConsumer buffer = buffers.getBuffer(RenderType.eyes(texture));
        corner(buffer, pose.last(), -half, -half, 0, 1);
        corner(buffer, pose.last(), half, -half, 1, 1);
        corner(buffer, pose.last(), half, half, 1, 0);
        corner(buffer, pose.last(), -half, half, 0, 0);
        pose.popPose();
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    @Override
    public ResourceLocation getTextureLocation(EmpPulseEntity pulse) {
        return CORE;
    }
}
