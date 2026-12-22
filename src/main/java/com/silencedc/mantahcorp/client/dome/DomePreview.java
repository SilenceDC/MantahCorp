package com.silencedc.mantahcorp.client.dome;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/** The outline of a planned dome. Only whoever plans it sees it, while the planner is in their hand. */
final class DomePreview {
    private record Outline(ClientLevel level, BlockPos center, String name, DomeShape shape, Direction facing, DomeEntrances entrances, boolean fits) {}

    @Nullable
    private static Outline outline;

    static void show(ClientLevel level, BlockPos center, String name, DomeShape shape, Direction facing, DomeEntrances entrances, boolean fits) {
        outline = new Outline(level, center, name, shape, facing, entrances, fits);
    }

    static Optional<PlannerScreen> resume() {
        return Optional.ofNullable(outline).map(o -> new PlannerScreen(o.center, o.name, o.facing));
    }

    static void clear() {
        outline = null;
    }

    static void render(Minecraft minecraft, RenderLevelStageEvent event) {
        Outline o = outline;
        if (o == null || minecraft.player == null) {
            return;
        }
        if (o.level != minecraft.level) {
            clear();
            return;
        }
        if (!minecraft.player.isHolding(ModItems.DOME_PLANNER.get())) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(o.center.getX() + 0.5 - camera.x, o.center.getY() - camera.y, o.center.getZ() + 0.5 - camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        float red = o.fits ? 0.49F : 1;
        float green = o.fits ? 0.92F : 0.45F;
        float blue = o.fits ? 1 : 0.4F;
        double r = o.shape.radius() + 0.5;
        double h = o.shape.height() - o.shape.wall() + 0.5;
        double wall = o.shape.wall();
        int steps = 48;
        for (int ring = 0; ring < 4; ring++) {
            double up = Math.PI / 2 * ring / 4;
            for (int i = 0; i < steps; i++) {
                line(poses, lines, point(r, h, wall, i, steps, up), point(r, h, wall, i + 1, steps, up), red, green, blue);
            }
        }
        for (int i = 0; i < steps; i++) {
            line(poses, lines, point(r, h, 0, i, steps, 0), point(r, h, 0, i + 1, steps, 0), red, green, blue);
        }
        for (int rib = 0; rib < 16; rib++) {
            line(poses, lines, point(r, h, 0, rib, 16, 0), point(r, h, wall, rib, 16, 0), red, green, blue);
            for (int i = 0; i < 12; i++) {
                line(poses, lines, point(r, h, wall, rib, 16, Math.PI / 2 * i / 12), point(r, h, wall, rib, 16, Math.PI / 2 * (i + 1) / 12), red, green, blue);
            }
        }
        if (o.fits) {
            for (DomeShape.Entrance entrance : o.shape.entrances(o.entrances, o.facing)) {
                AABB tunnel = AABB.encapsulatingFullBlocks(entrance.at(entrance.from(), -entrance.half(), 0), entrance.at(entrance.to(), entrance.half(), entrance.height() - 1))
                        .move(-0.5, 0, -0.5);
                LevelRenderer.renderLineBox(poses, lines, tunnel, 1, 0.75F, 0.3F, 1);
            }
        }
        buffers.endBatch(RenderType.lines());
        poses.popPose();
    }

    private static Vec3 point(double r, double h, double wall, int i, int steps, double up) {
        double around = Math.PI * 2 * i / steps;
        return new Vec3(Math.cos(around) * Math.cos(up) * r, wall + Math.sin(up) * h, Math.sin(around) * Math.cos(up) * r);
    }

    private static void line(PoseStack poses, VertexConsumer lines, Vec3 a, Vec3 b, float red, float green, float blue) {
        Vec3 way = b.subtract(a).normalize();
        PoseStack.Pose pose = poses.last();
        lines.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(red, green, blue, 1).setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
        lines.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(red, green, blue, 1).setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
    }

    private DomePreview() {}
}
