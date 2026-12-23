package com.silencedc.mantahcorp.client.robot;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.RobotStance;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

import java.util.Set;

/** Draws any robot whose model has the bones neck_look, head_look and eyes. */
public class RobotRenderer<T extends SecurityRobot> extends GeoEntityRenderer<T> {
    private static final int EYES_IDLE = 0xFFF4FBFF;
    private static final int EYES_WORKING = 0xFF4FE3FF;
    private static final int EYES_ALERT = 0xFFFF2A1E;
    private static final int MOUTH = 0xFF8DF0FF;
    private static final Set<String> MOUTH_BONES = Set.of("mouth", "mouth_lining", "jaw_lining");
    private static final int EYES_OFF = 0xFF23282C;
    private static final int EYES_CHARGING = 0xFF5CFF7A;

    /** Answers of {@link #glow} that are not a color. */
    protected static final int NOT_GLOWING = 0;
    private static final int HIDDEN = 1;

    private boolean drawingGlow;

    public RobotRenderer(EntityRendererProvider.Context context, String name, float shadow) {
        this(context, new Model<>(name), shadow);
    }

    protected RobotRenderer(EntityRendererProvider.Context context, Model<T> model, float shadow) {
        super(context, model);
        shadowRadius = shadow;
    }

    /** The color a bone shines in, if it does. */
    protected int glow(T robot, String bone) {
        if (MOUTH_BONES.contains(bone)) {
            return robot.isMouthLit() ? MOUTH : HIDDEN;
        }
        return bone.equals("eyes") || bone.equals("lights") ? eyeColor(robot) : NOT_GLOWING;
    }

    /**
     * Eyes, lights and a charging pulse are drawn at full brightness in the color of the robot's state. Doing
     * it here, on the bones that need it, avoids drawing the whole robot a second time for a glow layer.
     */
    @Override
    public void renderRecursively(PoseStack poseStack, T robot, GeoBone bone, RenderType renderType, MultiBufferSource bufferSource,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        int glow = glow(robot, bone.getName());
        if (glow == HIDDEN) {
            return;
        }
        if (glow != NOT_GLOWING) {
            drawingGlow = true;
            super.renderRecursively(poseStack, robot, bone, renderType, bufferSource, buffer, isReRender, partialTick,
                    LightTexture.FULL_BRIGHT, packedOverlay, glow);
            drawingGlow = false;
        } else {
            super.renderRecursively(poseStack, robot, bone, renderType, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        }
    }

    /** Surfaces facing up get full light in Minecraft, so glowing parts claim to face up. */
    @Override
    public void createVerticesOfQuad(GeoQuad quad, Matrix4f poseState, Vector3f normal, VertexConsumer buffer,
                                     int packedLight, int packedOverlay, int colour) {
        if (drawingGlow) {
            normal.set(0, 1, 0);
        }
        super.createVerticesOfQuad(quad, poseState, normal, buffer, packedLight, packedOverlay, colour);
    }

    private static int eyeColor(SecurityRobot robot) {
        if (robot.isAlert() && robot.stance() != RobotStance.OFF) {
            return EYES_ALERT;
        }
        return switch (robot.stance()) {
            case OFF -> EYES_OFF;
            case CHARGING -> EYES_CHARGING;
            case SITTING -> EYES_IDLE;
            case STANDING -> EYES_WORKING;
        };
    }

    protected static class Model<T extends SecurityRobot> extends DefaultedEntityGeoModel<T> {
        Model(String name) {
            super(MantahCorp.id(name));
        }

        /** Turning to look is shared between neck and head, on bones that no animation touches. */
        @Override
        public void setCustomAnimations(T robot, long instanceId, AnimationState<T> state) {
            EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
            boolean still = robot.stance() == RobotStance.CHARGING || robot.stance() == RobotStance.OFF;
            float yaw = still ? 0 : Mth.clamp(look.netHeadYaw(), -70, 70) * Mth.DEG_TO_RAD;
            float pitch = still ? 0 : Mth.clamp(look.headPitch(), -40, 30) * Mth.DEG_TO_RAD;
            // It leans into turns, the more the faster it goes.
            GeoBone root = getAnimationProcessor().getBone("root");
            if (root != null) {
                root.setRotZ(-robot.lean(state.getPartialTick()) * Mth.DEG_TO_RAD);
            }
            turn("neck_look", yaw * 0.45F, pitch * 0.3F);
            turn("head_look", yaw * 0.55F, pitch * 0.7F);
        }

        protected final void turn(String name, float yaw, float pitch) {
            GeoBone bone = getAnimationProcessor().getBone(name);
            if (bone != null) {
                bone.setRotY(yaw);
                bone.setRotX(pitch);
            }
        }
    }
}
