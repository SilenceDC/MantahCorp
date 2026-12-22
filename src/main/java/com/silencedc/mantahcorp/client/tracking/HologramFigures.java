package com.silencedc.mantahcorp.client.tracking;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.silencedc.mantahcorp.MantahCorp;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Dinosaurs made of light. The real renderer of a species is asked once to draw it, and its shape is kept
 * without the texture. After that a figure costs two draw calls, however large the dinosaur is.
 */
public final class HologramFigures {
    /** Sizes in blocks. It turns around the middle of its body and tail, so it needs no more room than it has to. */
    public record Figure(VertexBuffer mesh, float radius, float bottom, float top) {
        float height() {
            return top - bottom;
        }
    }

    private static final int FLOATS = 6;
    private static final Map<String, Optional<Figure>> FIGURES = new HashMap<>();

    static void clear() {
        FIGURES.values().forEach(figure -> figure.ifPresent(f -> f.mesh.close()));
        FIGURES.clear();
    }

    /** Empty if the species cannot be drawn. Must not be called while other shapes are being built. */
    public static Optional<Figure> of(String species, ClientLevel level) {
        return FIGURES.computeIfAbsent(species, id -> {
            try {
                return capture(id, level);
            } catch (RuntimeException e) {
                MantahCorp.LOGGER.warn("No hologram for {}", id, e);
                return Optional.empty();
            }
        });
    }

    private static Optional<Figure> capture(String species, ClientLevel level) {
        ResourceLocation id = ResourceLocation.tryParse(species);
        Entity entity = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(type -> type.create(level)).orElse(null);
        if (entity == null) {
            return Optional.empty();
        }
        Recorder recorder = new Recorder();
        Recorder ignored = new Recorder();
        RenderType[] body = new RenderType[1];
        EntityRenderer<? super Entity> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity);
        renderer.render(entity, 0, 1, new PoseStack(), type -> {
            // What comes after the body lies on top of it, such as its eyes and markings.
            if (body[0] == null && type.mode() == VertexFormat.Mode.QUADS) {
                body[0] = type;
            }
            return type == body[0] ? recorder : ignored;
        }, LightTexture.FULL_BRIGHT);
        recorder.finish();
        FloatArrayList points = recorder.points;
        int count = points.size() / FLOATS / 4 * 4;
        if (count == 0) {
            return Optional.empty();
        }
        float radius = 0;
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < count * FLOATS; i += FLOATS) {
            minX = Math.min(minX, points.getFloat(i));
            maxX = Math.max(maxX, points.getFloat(i));
            minZ = Math.min(minZ, points.getFloat(i + 2));
            maxZ = Math.max(maxZ, points.getFloat(i + 2));
        }
        float bottom = Float.MAX_VALUE;
        float top = -Float.MAX_VALUE;
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < count * FLOATS; i += FLOATS) {
            float x = points.getFloat(i) - (minX + maxX) / 2;
            float y = points.getFloat(i + 1);
            float z = points.getFloat(i + 2) - (minZ + maxZ) / 2;
            radius = Math.max(radius, (float) Math.hypot(x, z));
            bottom = Math.min(bottom, y);
            top = Math.max(top, y);
            // Lit from above and a little from the front, and the light turns with the figure.
            float shade = Math.clamp(0.72F + 0.26F * points.getFloat(i + 4) + 0.12F * points.getFloat(i + 5), 0.3F, 1);
            builder.addVertex(x, y, z).setColor(shade, shade, shade, 1);
        }
        VertexBuffer mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
        mesh.bind();
        mesh.upload(builder.buildOrThrow());
        VertexBuffer.unbind();
        return Optional.of(new Figure(mesh, Math.max(radius, 0.1F), bottom, Math.max(top, bottom + 0.1F)));
    }

    /** First only its depth, then its color where it is in front, so its inside never shines through. */
    static void draw(Figure figure, Matrix4f modelView, Matrix4f projection, float red, float green, float blue, float alpha) {
        var shader = GameRenderer.getPositionColorShader();
        if (shader == null || alpha <= 0.02F) {
            return;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.colorMask(false, false, false, false);
        figure.mesh.bind();
        figure.mesh.drawWithShader(modelView, projection, shader);
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.depthFunc(GL11.GL_EQUAL);
        RenderSystem.setShaderColor(red, green, blue, alpha);
        figure.mesh.drawWithShader(modelView, projection, shader);
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    /** On a screen, standing on the given point. */
    public static void draw(GuiGraphics graphics, Figure figure, float x, float y, float width, float height, float turn, float red, float green, float blue) {
        graphics.flush();
        float scale = Math.min(width / 2 / figure.radius, height / figure.height());
        Matrix4f place = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(graphics.pose().last().pose())
                .translate(x, y, 200).rotateX(-0.12F).scale(scale, -scale, scale).rotateY(turn).translate(0, -figure.bottom, 0);
        draw(figure, place, RenderSystem.getProjectionMatrix(), red, green, blue, 0.85F);
        RenderSystem.enableBlend();
    }

    /** Keeps places and normals and drops everything else. */
    private static final class Recorder implements VertexConsumer {
        final FloatArrayList points = new FloatArrayList();
        private final float[] point = new float[FLOATS];
        private boolean open;

        void finish() {
            if (open) {
                points.addElements(points.size(), point);
                open = false;
            }
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            finish();
            point[0] = x;
            point[1] = y;
            point[2] = z;
            open = true;
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            point[3] = x;
            point[4] = y;
            point[5] = z;
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }
    }

    private HologramFigures() {}
}
