package com.silencedc.mantahcorp.client.robot;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.RobotStance;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.model.data.EntityModelData;

/** The drone, its amber lights, and the energy barrier to the next drone in the ring. */
public final class DroneRenderer extends RobotRenderer<DroneEntity> {
    private static final ResourceLocation BARRIER = MantahCorp.id("textures/entity/barrier.png");
    private static final int AMBER = 0xFFFFB820;
    private static final int ORANGE = 0xFFFF8A18;
    private static final int DIMMED = 0xFF8A5A14;
    /** Blocks of barrier per repeat of its picture. */
    private static final float TILE = 2;
    private static final float TOP = 0.3F;

    public DroneRenderer(EntityRendererProvider.Context context) {
        super(context, new DroneModel(), 0.7F);
    }

    @Override
    protected int glow(DroneEntity drone, String bone) {
        if (bone.equals("emitters")) {
            return drone.hasBarrier() ? blink(drone.tickCount) ? ORANGE : DIMMED : NOT_GLOWING;
        }
        if (!bone.equals("eyes")) {
            return NOT_GLOWING;
        }
        if (drone.stance() == RobotStance.STANDING) {
            return drone.isAlert() ? blink(drone.tickCount) ? ORANGE : DIMMED : AMBER;
        }
        return drone.stance() == RobotStance.SITTING ? DIMMED : super.glow(drone, bone);
    }

    private static boolean blink(int tick) {
        return tick % 16 < 11;
    }

    @Override
    public void render(DroneEntity drone, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(drone, yaw, partialTick, pose, buffers, light);
        Entity other = drone.linked();
        if (other != null) {
            drawBarrier(drone, other.getPosition(partialTick).subtract(drone.getPosition(partialTick)), partialTick, pose.last(), buffers);
        }
    }

    private static void drawBarrier(DroneEntity drone, Vec3 to, float partialTick, PoseStack.Pose pose, MultiBufferSource buffers) {
        // By the clock of the world, so all sides of a ring blink together.
        long time = drone.level().getGameTime();
        float strength = blink((int) (time % 16)) ? 0.9F + 0.1F * Mth.sin((time % 200 + partialTick) * 1.7F) : 0.4F;
        int color = FastColor.ARGB32.colorFromFloat(1, strength, strength, strength);
        float from = -(time % 40 + partialTick) / 40;
        float until = from + (float) to.horizontalDistance() / TILE;
        float bottom = TOP - drone.barrierDrop();
        float x = (float) to.x;
        float y = (float) to.y;
        float z = (float) to.z;
        VertexConsumer buffer = buffers.getBuffer(RenderType.eyes(BARRIER));
        corner(buffer, pose, 0, bottom, 0, from, 1, color);
        corner(buffer, pose, x, bottom + y, z, until, 1, color);
        corner(buffer, pose, x, TOP + y, z, until, 0, color);
        corner(buffer, pose, 0, TOP, 0, from, 0, color);
        // And from the other side.
        corner(buffer, pose, 0, TOP, 0, from, 0, color);
        corner(buffer, pose, x, TOP + y, z, until, 0, color);
        corner(buffer, pose, x, bottom + y, z, until, 1, color);
        corner(buffer, pose, 0, bottom, 0, from, 1, color);
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private static final class DroneModel extends Model<DroneEntity> {
        private static final float LEAN = 0.9F;
        private static final float MAX_LEAN = 0.4F;

        DroneModel() {
            super("drone");
        }

        /** Leans into its flight, and points the camera at what it watches. */
        @Override
        public void setCustomAnimations(DroneEntity drone, long instanceId, AnimationState<DroneEntity> state) {
            Vec3 velocity = drone.shownVelocity();
            float yaw = Mth.lerp(state.getPartialTick(), drone.yBodyRotO, drone.yBodyRot) * Mth.DEG_TO_RAD;
            double ahead = -Mth.sin(yaw) * velocity.x + Mth.cos(yaw) * velocity.z;
            double right = -Mth.cos(yaw) * velocity.x - Mth.sin(yaw) * velocity.z;
            var tilt = getAnimationProcessor().getBone("tilt");
            if (tilt != null) {
                tilt.setRotX((float) Mth.clamp(-ahead * LEAN, -MAX_LEAN, MAX_LEAN));
                tilt.setRotZ((float) Mth.clamp(-right * LEAN, -MAX_LEAN, MAX_LEAN));
            }
            if (drone.isAirborne()) {
                EntityModelData look = state.getData(DataTickets.ENTITY_MODEL_DATA);
                turn("camera", Mth.clamp(look.netHeadYaw(), -60, 60) * Mth.DEG_TO_RAD, Mth.clamp(look.headPitch(), -70, 15) * Mth.DEG_TO_RAD);
            }
        }
    }
}
