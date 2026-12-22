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
import net.minecraft.world.phys.Vec3;

/** A glowing core inside a jagged bolt that points along its flight and flickers. */
public final class EmpPulseRenderer extends EntityRenderer<EmpPulseEntity> {
    private static final ResourceLocation CORE = MantahCorp.id("textures/entity/emp_core.png");
    private static final ResourceLocation BOLT = MantahCorp.id("textures/entity/emp_bolt.png");

    public EmpPulseRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EmpPulseEntity pulse, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float age = pulse.tickCount + partialTick;
        pose.pushPose();
        pose.translate(0, pulse.getBbHeight() / 2, 0);
        int flicker = (int) age;

        pose.pushPose();
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        quad(pose, buffers, CORE, 0.7F, 0.7F + 0.1F * Mth.sin(age * 2.1F), 0, 1);
        pose.popPose();

        // Two crossed sheets, so the bolt is visible from every side.
        Vec3 motion = pulse.getDeltaMovement();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(-motion.z, motion.x)));
        pose.mulPose(Axis.ZP.rotation((float) Math.atan2(motion.y, motion.horizontalDistance())));
        for (int sheet = 0; sheet < 2; sheet++) {
            float top = (flicker + sheet * 2) % 4 / 4F;
            pose.mulPose(Axis.XP.rotationDegrees(90 * sheet + 25 * (flicker % 3)));
            quad(pose, buffers, BOLT, 1.3F, 0.65F, top, top + 0.25F);
        }
        pose.popPose();
        super.render(pulse, yaw, partialTick, pose, buffers, light);
    }

    /** Drawn from both sides. */
    private static void quad(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float halfWidth, float halfHeight, float top, float bottom) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.eyes(texture));
        corner(buffer, pose.last(), -halfWidth, -halfHeight, 0, bottom);
        corner(buffer, pose.last(), halfWidth, -halfHeight, 1, bottom);
        corner(buffer, pose.last(), halfWidth, halfHeight, 1, top);
        corner(buffer, pose.last(), -halfWidth, halfHeight, 0, top);
        corner(buffer, pose.last(), -halfWidth, halfHeight, 0, top);
        corner(buffer, pose.last(), halfWidth, halfHeight, 1, top);
        corner(buffer, pose.last(), halfWidth, -halfHeight, 1, bottom);
        corner(buffer, pose.last(), -halfWidth, -halfHeight, 0, bottom);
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
