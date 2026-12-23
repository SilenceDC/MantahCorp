package com.silencedc.mantahcorp.client.medical;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.silencedc.mantahcorp.infrastructure.WallDeviceBlock;
import com.silencedc.mantahcorp.medical.MonitorBlock;
import com.silencedc.mantahcorp.medical.MonitorBlockEntity;
import com.silencedc.mantahcorp.medical.MonitorBlockEntity.Shown;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Draws what a medical monitor shows: the patient, its health, and its heartbeat. The page is 184 by 120
 * units. At the smallest size the screen is 2.875 by 1.875 blocks, and larger ones are simply scaled.
 */
public final class MonitorRenderer implements BlockEntityRenderer<MonitorBlockEntity> {
    private static final int WIDE = 184;
    private static final int TALL = 120;
    private static final float UNIT = 1 / 64F;
    /** The model's screen ends here, in front of the wall. */
    private static final float DEPTH = 2.05F / 16;
    private static final int TEXT = 0xFFE4F6FF;
    private static final int DIM = 0xFF7FB2D8;
    private static final int GREEN = 0xFF55F08A;
    private static final int AMBER = 0xFFFFB63E;
    private static final int RED = 0xFFFF5148;

    private final Font font;
    private final BlockRenderDispatcher blocks;

    public MonitorRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(MonitorBlockEntity monitor, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (monitor.getLevel() == null) {
            return;
        }
        Shown shown = monitor.shown();
        float time = monitor.getLevel().getGameTime() % 24000 + partialTick;
        BlockState state = monitor.getBlockState();
        float size = MonitorBlock.width(state) / 3F;
        Direction facing = state.getValue(WallDeviceBlock.FACING);
        frame(state, facing, size, LevelRenderer.getLightColor(monitor.getLevel(), monitor.getBlockPos().relative(facing)), pose, buffers, overlay);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.scale(size, size, 1);
        // The page has its origin at the upper left and grows downwards.
        pose.translate(-WIDE * UNIT / 2, TALL * UNIT / 2, -0.5 + DEPTH);
        pose.scale(UNIT, -UNIT, UNIT);

        boolean treating = shown.state().equals("treating");
        fill(pose, buffers, 0, 0, WIDE, 15, 0xFF123C78, 0);
        write(pose, buffers, shown.bay().isEmpty() ? text("title") : Component.literal(shown.bay()), 6, 4, 1, 80, TEXT);
        Component doing = text("state_" + shown.state());
        int stateColor = switch (shown.state()) {
            case "treating" -> GREEN;
            case "expected" -> AMBER;
            case "free" -> DIM;
            default -> RED;
        };
        write(pose, buffers, doing, WIDE - 6 - Math.min(90, font.width(doing)), 4, 1, 90, stateColor);

        if (shown.hasPatient()) {
            float full = shown.fraction();
            int color = full < 0.25F ? RED : full < 0.7F ? AMBER : GREEN;
            write(pose, buffers, Component.literal(shown.name()), 6, 21, 1.4F, 120, TEXT);
            write(pose, buffers, Component.literal(shown.species()), 6, 35, 1, 110, DIM);
            write(pose, buffers, Component.literal(Math.round(full * 100) + "%"), 134, 21, 2, 48, color);
            // Health, in small blocks.
            for (int i = 0; i < 20; i++) {
                boolean on = i < Math.ceil(full * 20);
                fill(pose, buffers, 6 + i * 8.65F, 48, 6 + i * 8.65F + 7, 56, on ? color : 0xFF14305A, 1);
            }
            write(pose, buffers, text("health", Math.round(shown.health()), Math.round(shown.maxHealth())), 6, 60, 1, 100, DIM);
            Component supplies = text("supplies", shown.supplies());
            write(pose, buffers, supplies, WIDE - 6 - Math.min(76, font.width(supplies)), 60, 1, 76, shown.supplies() == 0 ? RED : DIM);
            heartbeat(pose, buffers, time, treating ? 24 + (1 - full) * -8 : 24, color);
        } else {
            write(pose, buffers, text("idle_" + shown.state()), 6, 26, 1, WIDE - 12, DIM);
            heartbeat(pose, buffers, time, 0, 0xFF2C6CA8);
        }
        pose.popPose();
    }

    /** The case around the screen: the block's own model, stretched along the wall. */
    private void frame(BlockState state, Direction facing, float size, int light, PoseStack pose, MultiBufferSource buffers, int overlay) {
        boolean alongX = facing.getAxis() == Direction.Axis.Z;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.scale(alongX ? size : 1, size, alongX ? 1 : size);
        pose.translate(-0.5, -0.5, -0.5);
        blocks.getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.solidBlockSheet()), state, blocks.getBlockModel(state),
                1, 1, 1, light, overlay, ModelData.EMPTY, RenderType.solid());
        pose.popPose();
    }

    /** A line that is written from left to right, with a gap in front of the pen. Without a beat it is flat. */
    private static void heartbeat(PoseStack pose, MultiBufferSource buffers, float time, float beat, int color) {
        float top = 74;
        float middle = 98;
        fill(pose, buffers, 6, top, WIDE - 6, TALL - 5, 0xFF081C3C, 1);
        for (int x = 0; x <= 172; x += 14) {
            fill(pose, buffers, 6 + x, top, 6.5F + x, TALL - 5, 0xFF12305C, 2);
        }
        for (int y = 0; y <= 40; y += 10) {
            fill(pose, buffers, 6, top + y, WIDE - 6, top + y + 0.5F, 0xFF12305C, 2);
        }
        int width = WIDE - 14;
        float pen = time * 1.5F % width;
        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        for (int x = 0; x < width; x++) {
            float age = Mth.positiveModulo(pen - x, width);
            if (age > width - 14) {
                continue; // Just in front of the pen.
            }
            float written = time - age / 1.5F;
            float y1 = middle - pulse(written, beat);
            float y2 = middle - pulse(written + 1 / 1.5F, beat);
            int faded = (int) (255 * (1 - 0.75F * age / width)) << 24 | color & 0xFFFFFF;
            float up = Math.min(y1, y2) - 0.8F;
            float down = Math.max(y1, y2) + 0.8F;
            quad(buffer, pose, 7 + x, up, 8.1F + x, down, faded, 3);
        }
    }

    /** One heartbeat takes this many ticks. */
    private static float pulse(float time, float beat) {
        if (beat <= 0) {
            return 0;
        }
        float t = Mth.positiveModulo(time, beat) / beat;
        return 3 * bump(t, 0.2F, 0.05F) - 4 * bump(t, 0.33F, 0.018F) + 19 * bump(t, 0.38F, 0.02F) - 8 * bump(t, 0.43F, 0.02F) + 5 * bump(t, 0.62F, 0.06F);
    }

    private static float bump(float t, float at, float width) {
        float x = (t - at) / width;
        return (float) Math.exp(-x * x);
    }

    private void write(PoseStack pose, MultiBufferSource buffers, Component text, float x, float y, float size, int most, int color) {
        float fit = Math.min(size, (float) most / Math.max(1, font.width(text)));
        pose.pushPose();
        pose.translate(x, y + (size - fit) * 4, 0.2);
        pose.scale(fit, fit, 1);
        font.drawInBatch(text, 0, 0, color, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static void fill(PoseStack pose, MultiBufferSource buffers, float left, float top, float right, float bottom, int color, int layer) {
        quad(buffers.getBuffer(RenderType.debugQuads()), pose, left, top, right, bottom, color, layer);
    }

    /** Layers lie half a millimeter apart. */
    private static void quad(VertexConsumer buffer, PoseStack pose, float left, float top, float right, float bottom, int color, int layer) {
        PoseStack.Pose p = pose.last();
        float z = layer * 0.05F;
        buffer.addVertex(p, left, top, z).setColor(color);
        buffer.addVertex(p, left, bottom, z).setColor(color);
        buffer.addVertex(p, right, bottom, z).setColor(color);
        buffer.addVertex(p, right, top, z).setColor(color);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("monitor.mantahcorp." + key, args);
    }

    @Override
    public AABB getRenderBoundingBox(MonitorBlockEntity monitor) {
        return new AABB(monitor.getBlockPos()).inflate(MonitorBlock.width(monitor.getBlockState()) / 2.0);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }
}
