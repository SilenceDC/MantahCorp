package com.silencedc.mantahcorp.client.medical;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.medical.ArmPose;
import com.silencedc.mantahcorp.medical.TreatmentArmBlockEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Turns the joints of a treatment arm, and draws the light at its hand while it works. */
public final class TreatmentArmRenderer extends GeoBlockRenderer<TreatmentArmBlockEntity> {
    private static final int WORKING = 0xFF6FF0FF;
    private static final int RESTING = 0xFF3E7C8C;
    private static final double RANGE = 6;
    /** How far the light reaches from the hand. */
    private static final double LIGHT = 0.8;

    private boolean drawingGlow;

    public TreatmentArmRenderer() {
        super(new Model());
    }

    @Override
    public void render(TreatmentArmBlockEntity arm, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        super.render(arm, partialTick, pose, buffers, light, overlay);
        Vec3 work = arm.work();
        if (work == null) {
            return;
        }
        ArmPose bent = arm.pose(partialTick);
        double[] hand = bent.hand();
        double[] along = bent.pointing();
        Vec3 from = new Vec3(hand[0], hand[1], hand[2]);
        Vec3 to = work.subtract(Vec3.atBottomCenterOf(arm.getBlockPos()));
        if (from.distanceTo(to) < 2.5) {
            float flicker = 0.75F + 0.25F * (float) Math.sin((arm.age() + partialTick) * 1.7);
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            Beams.ray(pose, buffers, from, from.add(along[0] * LIGHT, along[1] * LIGHT, along[2] * LIGHT), 0.06, 0x9FF6FF, (int) (190 * flicker));
            pose.popPose();
        }
    }

    @Override
    public void renderRecursively(PoseStack pose, TreatmentArmBlockEntity arm, GeoBone bone, RenderType renderType, MultiBufferSource buffers,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int light, int overlay, int colour) {
        if (bone.getName().startsWith("glow")) {
            drawingGlow = true;
            super.renderRecursively(pose, arm, bone, renderType, buffers, buffer, isReRender, partialTick, LightTexture.FULL_BRIGHT, overlay,
                    arm.work() == null ? RESTING : WORKING);
            drawingGlow = false;
        } else {
            super.renderRecursively(pose, arm, bone, renderType, buffers, buffer, isReRender, partialTick, light, overlay, colour);
        }
    }

    /** Surfaces facing up get full light in Minecraft, so glowing parts claim to face up. */
    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f poseState, Vector3f normal, VertexConsumer buffer, int light, int overlay, int colour) {
        if (drawingGlow) {
            normal.set(0, 1, 0);
        }
        super.createVerticesOfQuad(quad, poseState, normal, buffer, light, overlay, colour);
    }

    @Override
    public AABB getRenderBoundingBox(TreatmentArmBlockEntity arm) {
        return new AABB(arm.getBlockPos()).inflate(RANGE);
    }

    private static final class Model extends DefaultedEntityGeoModel<TreatmentArmBlockEntity> {
        Model() {
            super(MantahCorp.id("treatment_arm"));
        }

        @Override
        public void setCustomAnimations(TreatmentArmBlockEntity arm, long instanceId, AnimationState<TreatmentArmBlockEntity> state) {
            ArmPose pose = arm.pose(state.getPartialTick());
            turn("turret", pose.yaw(), 0);
            turn("upper", 0, -pose.upper());
            turn("fore", 0, -pose.fore());
        }

        private void turn(String name, float yaw, float pitch) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                bone.setRotY(yaw);
                bone.setRotX(pitch);
            }
        }
    }
}
