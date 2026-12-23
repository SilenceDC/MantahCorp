package com.silencedc.mantahcorp.client.infrastructure;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.infrastructure.DoorMesh.Face;
import com.silencedc.mantahcorp.client.infrastructure.DoorMesh.Material;
import com.silencedc.mantahcorp.infrastructure.DoorBlockEntity;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws a whole door from its corner block: two leaves that slide apart, or one if it is a block wide. */
public final class DoorRenderer implements BlockEntityRenderer<DoorBlockEntity> {
    private static final ResourceLocation LAMP = MantahCorp.id("textures/entity/door_lamp.png");
    private static final Map<Material, ResourceLocation> TEXTURES = new EnumMap<>(Map.of(
            Material.PLATE, MantahCorp.id("textures/entity/door_plate.png"),
            Material.DARK, MantahCorp.id("textures/entity/door_dark.png"),
            Material.STEEL, MantahCorp.id("textures/entity/door_steel.png"),
            Material.STRIPES, MantahCorp.id("textures/entity/door_stripes.png"),
            Material.LAMP, LAMP));
    private static final ResourceLocation FIELD = MantahCorp.id("textures/entity/barrier.png");
    private static final int RED = 0xFFFF3B30;
    private static final int GREEN = 0xFF4BFF62;
    private static final int AMBER = 0xFFFFB020;
    private static final int WHITE = 0xFFFFFFFF;

    private record Size(DoorKind kind, int width, int height) {}

    private final Map<Size, DoorMesh> meshes = new HashMap<>();

    public DoorRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(DoorBlockEntity door, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        int width = door.width();
        int height = door.height();
        float leaf = width == 1 ? 1 : width / 2F;
        float progress = door.progress(partialTick);
        boolean barrier = door.kind() == DoorKind.BARRIER;
        float shift = barrier ? 0 : leaf * door.apart(partialTick);
        float sunk = 1 - 0.35F * Mth.clamp(progress / DoorBlockEntity.UNLOCKING, 0, 1);
        int lamp = barrier ? progress < 1 ? RED : GREEN : door.isMoving() ? AMBER : door.isLocked() ? RED : GREEN;
        DoorMesh mesh = meshes.computeIfAbsent(new Size(door.kind(), width, height), size -> new DoorMesh(size.kind, leaf, height));

        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        if (!door.alongX()) {
            pose.mulPose(Axis.YP.rotationDegrees(-90));
        }
        pose.translate(-0.5, 0, 0);
        int brightness = light(door);
        if (width == 1) {
            draw(mesh, shift, leaf, sunk, lamp, pose.last(), buffers, brightness);
        } else {
            pose.translate(leaf, 0, 0);
            draw(mesh, shift, leaf, sunk, lamp, pose.last(), buffers, brightness);
            pose.mulPose(Axis.YP.rotationDegrees(180)); // Both sides of a leaf look the same.
            draw(mesh, shift, leaf, sunk, lamp, pose.last(), buffers, brightness);
        }
        if (barrier && progress < 1) {
            drawField(door, width == 1 ? 0 : -leaf, leaf, height * (1 - progress), partialTick, pose.last(), buffers);
        }
        pose.popPose();
    }

    /** The energy field rises out of the rail. */
    private static void drawField(DoorBlockEntity door, float left, float right, float height, float partialTick, PoseStack.Pose pose, MultiBufferSource buffers) {
        long time = door.getLevel() == null ? 0 : door.getLevel().getGameTime();
        int color = FastColor.ARGB32.colorFromFloat(0.82F + 0.12F * Mth.sin((time % 200 + partialTick) * 0.9F), 1, 1, 1);
        float from = -(time % 60 + partialTick) / 60;
        float until = from + (right - left) / 2;
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentEmissive(FIELD));
        field(buffer, pose, left, 0.05F, from, 1, color);
        field(buffer, pose, right, 0.05F, until, 1, color);
        field(buffer, pose, right, height, until, 0, color);
        field(buffer, pose, left, height, from, 0, color);
    }

    private static void field(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float u, float v, int color) {
        buffer.addVertex(pose, x, y, 0).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    /** From the brighter side of the middle. Inside the blocks of the door itself it may be dark. */
    private static int light(DoorBlockEntity door) {
        if (door.getLevel() == null) {
            return LightTexture.FULL_BRIGHT;
        }
        Direction across = door.alongX() ? Direction.EAST : Direction.SOUTH;
        BlockPos middle = door.getBlockPos().relative(across, door.width() / 2).above(door.height() / 2);
        Direction front = across.getClockWise();
        int a = LevelRenderer.getLightColor(door.getLevel(), middle.relative(front));
        int b = LevelRenderer.getLightColor(door.getLevel(), middle.relative(front.getOpposite()));
        return LightTexture.pack(Math.max(LightTexture.block(a), LightTexture.block(b)), Math.max(LightTexture.sky(a), LightTexture.sky(b)));
    }

    private static void draw(DoorMesh mesh, float shift, float limit, float sunk, int lamp, PoseStack.Pose pose, MultiBufferSource buffers, int light) {
        // One material after the other, because changing the texture ends a batch.
        for (Material material : Material.values()) {
            boolean glows = material == Material.LAMP;
            VertexConsumer buffer = buffers.getBuffer(glows ? RenderType.entityTranslucentEmissive(TEXTURES.get(material))
                    : RenderType.entityCutoutNoCull(TEXTURES.get(material)));
            draw(mesh.faces(), material, shift, limit, 1, glows ? lamp : WHITE, pose, buffer, glows ? LightTexture.FULL_BRIGHT : light);
            draw(mesh.lock(), material, shift, limit, sunk, glows ? lamp : WHITE, pose, buffer, glows ? LightTexture.FULL_BRIGHT : light);
        }
    }

    private static void draw(List<Face> faces, Material material, float shift, float limit, float depth, int color,
                             PoseStack.Pose pose, VertexConsumer buffer, int light) {
        for (Face face : faces) {
            if (face.material() != material) {
                continue;
            }
            float[][] points = shift == 0 ? face.points() : DoorMesh.clip(face.points(), shift, limit);
            if (points == null) {
                continue;
            }
            // A fan of quads. The last one may be a triangle with one corner twice.
            for (int i = 1; i < points.length - 1; i += 2) {
                corner(buffer, pose, face, points[0], shift, depth, color, light);
                corner(buffer, pose, face, points[i], shift, depth, color, light);
                corner(buffer, pose, face, points[i + 1], shift, depth, color, light);
                corner(buffer, pose, face, points[Math.min(i + 2, points.length - 1)], shift, depth, color, light);
            }
        }
    }

    private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Face face, float[] p, float shift, float depth, int color, int light) {
        buffer.addVertex(pose, p[0] + shift, p[1], p[2] * depth).setColor(color).setUv(p[3], p[4]).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, face.nx(), face.ny(), face.nz());
    }

    @Override
    public AABB getRenderBoundingBox(DoorBlockEntity door) {
        BlockPos pos = door.getBlockPos();
        int along = door.width() - 1;
        return AABB.encapsulatingFullBlocks(pos, pos.offset(door.alongX() ? along : 0, door.height() - 1, door.alongX() ? 0 : along));
    }

    @Override
    public boolean shouldRenderOffScreen(DoorBlockEntity door) {
        return door.width() > 4 || door.height() > 4;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }
}
