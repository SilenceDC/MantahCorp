package com.silencedc.mantahcorp.client.medical;

import com.mojang.blaze3d.vertex.PoseStack;
import com.silencedc.mantahcorp.client.robot.RobotRenderer;
import com.silencedc.mantahcorp.robot.BradEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** B.R.A.D., with the light of its scanner while it looks at a patient. */
public final class BradRenderer extends RobotRenderer<BradEntity> {
    private static final int LIGHT = 0x4FE3FF;
    private static final float SPEED = 0.09F;

    public BradRenderer(EntityRendererProvider.Context context) {
        super(context, "brad", 0.7F);
    }

    @Override
    public void render(BradEntity brad, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(brad, yaw, partialTick, pose, buffers, light);
        Entity patient = brad.scanned();
        if (patient == null) {
            return;
        }
        Vec3 own = brad.getPosition(partialTick);
        Vec3 to = patient.getPosition(partialTick).subtract(own);
        Vec3 flat = new Vec3(to.x, 0, to.z).normalize();
        Vec3 across = new Vec3(-flat.z, 0, flat.x).scale(patient.getBbWidth() * 0.6);
        Vec3 from = new Vec3(0, brad.getEyeHeight() - 0.1, 0).add(flat.scale(0.35));
        // The near side of the body, from its feet to its back and down again.
        float part = 0.5F - 0.5F * Mth.cos((brad.tickCount + partialTick) * SPEED);
        Vec3 at = to.subtract(flat.scale(patient.getBbWidth() * 0.4)).add(0, patient.getBbHeight() * part, 0);
        Beams.fan(pose, buffers, from, at.subtract(across), at.add(across), LIGHT, 110);
        Beams.ray(pose, buffers, at.subtract(across), at.add(across), 0.05, 0xB6F6FF, 220);
    }

    /** The light may be in view while the robot is not. */
    @Override
    public boolean shouldRender(BradEntity brad, Frustum frustum, double x, double y, double z) {
        return super.shouldRender(brad, frustum, x, y, z) || brad.scanned() != null && brad.shouldRender(x, y, z);
    }
}
