package com.silencedc.mantahcorp.client.sea;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.sea.BuoyBlockEntity;
import com.silencedc.mantahcorp.sea.SeaWall;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** The chain of a buoy, and the energy walls that start there. */
public final class BuoyRenderer implements BlockEntityRenderer<BuoyBlockEntity> {
    private static final ResourceLocation WALL = MantahCorp.id("textures/entity/sea_barrier.png");
    private static final ResourceLocation CHAIN = ResourceLocation.withDefaultNamespace("textures/block/chain.png");
    /** Blocks for each repeat of the picture. */
    private static final float TILE = 4;
    private static final float TOP = 0.55F;
    private static final float DEEPEST_CHAIN = 40;

    @Override
    public void render(BuoyBlockEntity buoy, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockPos pos = buoy.getBlockPos();
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        float deep = 6;
        long time = buoy.getLevel() == null ? 0 : buoy.getLevel().getGameTime();
        for (SeaWall wall : buoy.walls()) {
            float[] depths = buoy.depths(wall);
            deep = depths[0];
            BlockPos other = wall.other(pos);
            if (pos.compareTo(other) < 0) {
                wall(wall, depths, other.getX() - pos.getX(), other.getY() - pos.getY(), other.getZ() - pos.getZ(), time, partialTick, pose.last(), buffers);
            }
        }
        chain(Math.min(deep, DEEPEST_CHAIN), pose.last(), buffers, light);
        pose.popPose();
    }

    private static void wall(SeaWall wall, float[] depths, float x, float y, float z, long time, float partialTick, PoseStack.Pose pose, MultiBufferSource buffers) {
        float strength = 0.72F + 0.12F * Mth.sin((time % 400 + partialTick) * Mth.TWO_PI / 80);
        int color = FastColor.ARGB32.colorFromFloat(strength, wall.gate() ? 0.55F : 1, 1, wall.gate() ? 0.6F : 1);
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(WALL));
        int parts = depths.length - 1;
        float length = (float) wall.length();
        float flow = (time % 160 + partialTick) / 160;
        for (int i = 0; i < parts; i++) {
            float a = (float) i / parts;
            float b = (float) (i + 1) / parts;
            // An open gate is only a line on the water.
            float lowA = wall.open() ? TOP - 0.3F : -depths[i];
            float lowB = wall.open() ? TOP - 0.3F : -depths[i + 1];
            float uA = a * length / TILE;
            float uB = b * length / TILE;
            corner(buffer, pose, x * a, y * a + lowA, z * a, uA, (TOP - lowA) / TILE - flow, color);
            corner(buffer, pose, x * b, y * b + lowB, z * b, uB, (TOP - lowB) / TILE - flow, color);
            corner(buffer, pose, x * b, y * b + TOP, z * b, uB, -flow, color);
            corner(buffer, pose, x * a, y * a + TOP, z * a, uA, -flow, color);
        }
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z, float u, float v, int color) {
        buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    private static void chain(float deep, PoseStack.Pose pose, MultiBufferSource buffers, int light) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(CHAIN));
        for (float from = 0; from < deep; from++) {
            float to = Math.min(deep, from + 1);
            float v = to - from;
            link(buffer, pose, 0.094F, 0, from, to, 0, v, light);
            link(buffer, pose, 0, 0.094F, from, to, 3 / 16F, v, light);
        }
    }

    private static void link(VertexConsumer buffer, PoseStack.Pose pose, float x, float z, float from, float to, float u, float v, int light) {
        float[][] corners = {{-1, to, 0, v}, {1, to, 3 / 16F, v}, {1, from, 3 / 16F, 0}, {-1, from, 0, 0}};
        for (float[] c : corners) {
            buffer.addVertex(pose, x * c[0], -c[1], z * c[0]).setColor(0xFFFFFFFF).setUv(u + c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(BuoyBlockEntity buoy) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 160;
    }

    @Override
    public AABB getRenderBoundingBox(BuoyBlockEntity buoy) {
        AABB box = new AABB(buoy.getBlockPos());
        for (SeaWall wall : buoy.walls()) {
            box = box.minmax(new AABB(wall.other(buoy.getBlockPos())));
        }
        return box.inflate(1).expandTowards(0, -64, 0);
    }
}
