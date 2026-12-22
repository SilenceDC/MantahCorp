package com.silencedc.mantahcorp.client.tracking;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.tracking.Boundary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The borders of areas in the world, for whoever holds a boundary tool, and the one being marked. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
final class BoundaryView {
    private static final int NEW = 0xFFFFC857;
    private static final int STEPS = 64;

    private static List<Boundary> boundaries = List.of();
    @Nullable
    private static AABB plan;

    static void show(List<Boundary> known) {
        boundaries = known;
    }

    static void plan(@Nullable BlockPos low, @Nullable BlockPos high) {
        plan = low == null || high == null ? null : AABB.encapsulatingFullBlocks(low, high);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        boundaries = List.of();
        plan = null;
        HologramPanels.clear();
        TerrainMap.clear();
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || player == null || minecraft.level == null) {
            return;
        }
        ItemStack tool = player.getMainHandItem().is(ModItems.BOUNDARY_TOOL.get()) ? player.getMainHandItem() : player.getOffhandItem();
        boolean held = tool.is(ModItems.BOUNDARY_TOOL.get());
        AABB marked = held ? marked(player, tool) : null;
        if (plan == null && marked == null && (!held || boundaries.isEmpty())) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poses = event.getPoseStack();
        poses.pushPose();
        poses.translate(-camera.x, -camera.y, -camera.z);
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        if (plan != null || marked != null) {
            box(poses, lines, (plan != null ? plan : marked).inflate(0.03), NEW);
        }
        if (held) {
            for (Boundary boundary : boundaries) {
                AABB box = new AABB(boundary.minX(), boundary.minY(), boundary.minZ(), boundary.maxX() + 1, boundary.maxY() + 1, boundary.maxZ() + 1);
                if (boundary.round()) {
                    circle(poses, lines, box, TabletStyle.color(boundary.tone()));
                } else {
                    box(poses, lines, box.inflate(0.01), TabletStyle.color(boundary.tone()));
                }
            }
        }
        buffers.endBatch(RenderType.lines());
        if (held) {
            for (Boundary boundary : boundaries) {
                name(minecraft, event, poses, buffers, boundary);
            }
            buffers.endBatch();
        }
        poses.popPose();
    }

    @Nullable
    private static AABB marked(LocalPlayer player, ItemStack tool) {
        GlobalPos first = tool.get(ModItems.MARKED.get());
        if (first == null || !first.dimension().equals(player.level().dimension())) {
            return null;
        }
        AABB box = new AABB(first.pos());
        // Until it is marked, the other corner is where the player looks.
        if (player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit && !player.level().getBlockState(hit.getBlockPos()).isAir()) {
            box = box.minmax(new AABB(hit.getBlockPos()));
        } else {
            box = box.minmax(new AABB(player.blockPosition().below()));
        }
        return box;
    }

    private static void box(PoseStack poses, VertexConsumer lines, AABB box, int color) {
        LevelRenderer.renderLineBox(poses, lines, box, FastColor.ARGB32.red(color) / 255F, FastColor.ARGB32.green(color) / 255F, FastColor.ARGB32.blue(color) / 255F, 1);
    }

    private static void circle(PoseStack poses, VertexConsumer lines, AABB box, int color) {
        Vec3 middle = box.getCenter();
        double radius = box.getXsize() / 2;
        // At the floor of the dome and a little above, where one sees it from the inside.
        for (double y : new double[]{box.minY + 4.05, box.minY + 6}) {
            for (int i = 0; i < STEPS; i++) {
                double a = Math.PI * 2 * i / STEPS;
                double b = Math.PI * 2 * (i + 1) / STEPS;
                Vec3 from = new Vec3(middle.x + Math.cos(a) * radius, y, middle.z + Math.sin(a) * radius);
                Vec3 to = new Vec3(middle.x + Math.cos(b) * radius, y, middle.z + Math.sin(b) * radius);
                Vec3 way = to.subtract(from).normalize();
                PoseStack.Pose pose = poses.last();
                lines.addVertex(pose, (float) from.x, (float) from.y, (float) from.z).setColor(color).setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
                lines.addVertex(pose, (float) to.x, (float) to.y, (float) to.z).setColor(color).setNormal(pose, (float) way.x, (float) way.y, (float) way.z);
            }
        }
    }

    /** Above the point of the border that is closest to the player. */
    private static void name(Minecraft minecraft, RenderLevelStageEvent event, PoseStack poses, MultiBufferSource buffers, Boundary boundary) {
        Vec3 camera = event.getCamera().getPosition();
        double x = Math.clamp(camera.x, boundary.minX(), boundary.maxX() + 1);
        double z = Math.clamp(camera.z, boundary.minZ(), boundary.maxZ() + 1);
        if (x == camera.x && z == camera.z) {
            x = (boundary.minX() + boundary.maxX() + 1) / 2.0;
            z = (boundary.minZ() + boundary.maxZ() + 1) / 2.0;
        }
        double y = Math.clamp(camera.y + 1.5, boundary.minY(), boundary.maxY() + 1);
        float size = (float) Math.max(0.025, Math.sqrt(camera.distanceToSqr(x, y, z)) * 0.0035);
        poses.pushPose();
        poses.translate(x, y, z);
        poses.mulPose(event.getCamera().rotation());
        poses.scale(size, -size, size);
        Font font = minecraft.font;
        font.drawInBatch(boundary.name(), -font.width(boundary.name()) / 2F, 0, TabletStyle.color(boundary.tone()), false, poses.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0x80000000, LightTexture.FULL_BRIGHT);
        poses.popPose();
    }

    private BoundaryView() {}
}
