package com.silencedc.mantahcorp.client.medical;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Light made of flat, glowing triangles. */
final class Beams {
    /** From a point to a line across, bright at the line. */
    static void fan(PoseStack pose, MultiBufferSource buffers, Vec3 from, Vec3 left, Vec3 right, int color, int alpha) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose p = pose.last();
        // Both sides, because the render type hides backs.
        corner(buffer, p, from, color, alpha / 3);
        corner(buffer, p, from, color, alpha / 3);
        corner(buffer, p, left, color, alpha);
        corner(buffer, p, right, color, alpha);
        corner(buffer, p, from, color, alpha / 3);
        corner(buffer, p, from, color, alpha / 3);
        corner(buffer, p, right, color, alpha);
        corner(buffer, p, left, color, alpha);
    }

    /** A thin beam, as two crossed strips. */
    static void ray(PoseStack pose, MultiBufferSource buffers, Vec3 from, Vec3 to, double width, int color, int alpha) {
        Vec3 along = to.subtract(from).normalize();
        Vec3 side = along.cross(Math.abs(along.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(width / 2);
        Vec3 up = along.cross(side).normalize().scale(width / 2);
        strip(pose, buffers, from, to, side, color, alpha);
        strip(pose, buffers, from, to, up, color, alpha);
    }

    static void strip(PoseStack pose, MultiBufferSource buffers, Vec3 from, Vec3 to, Vec3 half, int color, int alpha) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose p = pose.last();
        Vec3[] corners = {from.subtract(half), to.subtract(half), to.add(half), from.add(half)};
        for (int i = 0; i < 4; i++) {
            corner(buffer, p, corners[i], color, alpha);
        }
        for (int i = 3; i >= 0; i--) {
            corner(buffer, p, corners[i], color, alpha);
        }
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, int color, int alpha) {
        buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z)
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, Mth.clamp(alpha, 0, 255));
    }

    private Beams() {}
}
