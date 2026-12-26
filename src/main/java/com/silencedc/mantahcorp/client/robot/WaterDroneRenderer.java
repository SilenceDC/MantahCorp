package com.silencedc.mantahcorp.client.robot;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.robot.WaterDroneEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;

/** The water drone and the energy wall between two of them. */
public final class WaterDroneRenderer extends RobotRenderer<WaterDroneEntity> {
    private static final ResourceLocation WALL = MantahCorp.id("textures/entity/sea_barrier.png");
    private static final int CYAN = 0xFF6FE8FF;
    private static final float HIGH = 2.6F;
    private static final float DEEP = 2.2F;
    private static final float TILE = 4;

    public WaterDroneRenderer(EntityRendererProvider.Context context) {
        super(context, new Swimmer(), 0.5F);
    }

    @Override
    protected int glow(WaterDroneEntity drone, String bone) {
        return bone.equals("emitters") ? drone.hasBarrier() ? CYAN : NOT_GLOWING : super.glow(drone, bone);
    }

    @Override
    public void render(WaterDroneEntity drone, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(drone, yaw, partialTick, pose, buffers, light);
        Entity other = drone.linked();
        if (other != null) {
            Vec3 to = other.getPosition(partialTick).subtract(drone.getPosition(partialTick));
            float flow = (drone.level().getGameTime() % 80 + partialTick) / 80;
            float until = (float) to.horizontalDistance() / TILE;
            float x = (float) to.x;
            float y = (float) to.y;
            float z = (float) to.z;
            float tall = (HIGH + DEEP) / TILE;
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(WALL));
            corner(buffer, pose.last(), 0, -DEEP, 0, 0, tall - flow);
            corner(buffer, pose.last(), x, y - DEEP, z, until, tall - flow);
            corner(buffer, pose.last(), x, y + HIGH, z, until, -flow);
            corner(buffer, pose.last(), 0, HIGH, 0, 0, -flow);
        }
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(0xE6FFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private static final class Swimmer extends Model<WaterDroneEntity> {
        Swimmer() {
            super("water_drone");
        }

        /** Points where it swims. */
        @Override
        public void setCustomAnimations(WaterDroneEntity drone, long instanceId, AnimationState<WaterDroneEntity> state) {
            Vec3 velocity = drone.shownVelocity();
            var tilt = getAnimationProcessor().getBone("tilt");
            if (tilt != null) {
                double ahead = Math.max(0.08, velocity.horizontalDistance());
                tilt.setRotX((float) Mth.clamp(Mth.atan2(velocity.y, ahead), -0.6, 0.6));
                tilt.setRotZ(-drone.lean(state.getPartialTick()) * 2 * Mth.DEG_TO_RAD);
            }
        }
    }
}
