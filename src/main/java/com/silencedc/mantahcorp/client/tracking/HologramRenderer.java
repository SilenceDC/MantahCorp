package com.silencedc.mantahcorp.client.tracking;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.silencedc.mantahcorp.client.tracking.HologramFigures.Figure;
import com.silencedc.mantahcorp.client.tracking.HologramPanels.Panel;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.PanelRow;
import com.silencedc.mantahcorp.tracking.Hologram;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.Collection;

/** Draws one panel after the other: its frame and gauges, its words, and the dinosaur in front of it. */
final class HologramRenderer {
    /** A panel is this many units wide and high, and a letter is eight units high. */
    private static final float WIDE = 160;
    private static final float HIGH = (float) (WIDE * PanelRow.SHAPE);
    private static final float CUT = 13;
    private static final int LIGHT = 0xFF7DEBFF;
    private static final int DEEP = 0xFF0B3A82;
    private static final int GREY = 0xFFB4BEC6;
    private static final int DEEP_GREY = 0xFF2B323A;
    private static final int AMBER = 0xFFFFC857;
    private static final int RED = 0xFFFF4B4B;
    private static final float FIGURE_X = 105;
    private static final float FIGURE_FEET = 82;
    private static final float FIGURE_WIDE = 88;
    private static final float FIGURE_HIGH = 52;

    static void render(DomeRecord dome, Collection<Panel> panels, PanelRow.Place place, ClientLevel level, RenderLevelStageEvent event, float partialTick, float power) {
        Vec3 camera = event.getCamera().getPosition();
        Vec3 center = dome.center().getBottomCenter();
        float time = (level.getGameTime() % 72000 + partialTick) / 20F;
        float fogStart = RenderSystem.getShaderFogStart();
        // They shine by themselves, so one can read them in a sandstorm.
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        for (Panel panel : panels) {
            float open = panel.unfolded(partialTick);
            if (open <= 0 || Double.isNaN(panel.angle)) {
                continue;
            }
            double angle = panel.angle(partialTick);
            Vec3 at = center.add(Math.sin(angle) * place.out(), place.y() + Math.sin(time * 0.9 + angle * 3) * place.height() * 0.012, Math.cos(angle) * place.out());
            if (!event.getFrustum().isVisible(AABB.ofSize(at, place.width() * 1.2, place.height() * 1.2, place.width() * 1.2))) {
                continue;
            }
            Matrix4f upright = new Matrix4f().translate((float) (at.x - camera.x), (float) (at.y - camera.y), (float) (at.z - camera.z))
                    .rotateY((float) (angle + Math.PI));
            draw(panel.shown, upright, (float) place.width() / WIDE, open, panel.lit(partialTick), power, time, level, event);
        }
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShaderFogStart(fogStart);
    }

    private static void draw(Hologram shown, Matrix4f upright, float scale, float open, float lit, float power, float time, ClientLevel level, RenderLevelStageEvent event) {
        // Before anything else, because the first time it builds a mesh of its own.
        Figure figure = HologramFigures.of(shown.species(), level).orElse(null);
        int bright = FastColor.ARGB32.lerp(lit, GREY, LIGHT);
        int deep = FastColor.ARGB32.lerp(lit, DEEP_GREY, DEEP);
        // First a bright line, which then opens to both sides.
        float tall = Math.max(0.02F, Mth.clamp(open * 1.6F - 0.6F, 0, 1));
        float across = Mth.clamp(open * 2.5F, 0, 1);
        float content = Mth.clamp(open * 4 - 3, 0, 1) * power;
        Matrix4f page = new Matrix4f(upright).scale(scale * across, -scale * tall, scale).translate(-WIDE / 2, -HIGH / 2, 0);

        Shapes shapes = new Shapes(page);
        frame(shapes, bright, deep, power, time);
        if (content > 0) {
            gauges(shapes, shown, bright, content, lit, time);
        }
        shapes.draw();
        if (content <= 0) {
            return;
        }
        words(shown, page, bright, content, lit);
        if (figure != null) {
            float size = Math.min(FIGURE_WIDE / 2 / figure.radius(), FIGURE_HIGH / figure.height()) * scale;
            Matrix4f body = new Matrix4f(event.getModelViewMatrix()).mul(upright)
                    .translate((FIGURE_X - WIDE / 2) * scale, (HIGH / 2 - FIGURE_FEET) * scale, 0)
                    .scale(size).rotateY(time * 0.45F * (0.25F + 0.75F * lit)).translate(0, -figure.bottom(), 0);
            HologramFigures.draw(figure, body, event.getProjectionMatrix(), red(bright), green(bright), blue(bright), content * (0.62F + 0.3F * lit));
        }
        if (lit < 1) {
            // In front of the figure.
            Matrix4f front = new Matrix4f(upright).translate(0, 0, FIGURE_WIDE / 2 * scale).scale(scale, -scale, scale).translate(-WIDE / 2, -HIGH / 2, 0);
            Shapes sign = new Shapes(front);
            int color = fade(RED, content * (1 - lit) * (shown.escaped() ? 0.7F + 0.3F * Mth.sin(time * 6) : 0.85F));
            float middle = FIGURE_FEET - 27;
            sign.ring(FIGURE_X, middle, 31, 31, 3.4F, color);
            sign.line(FIGURE_X - 20.5F, middle - 20.5F, FIGURE_X + 20.5F, middle + 20.5F, 3.4F, color);
            sign.draw();
        }
    }

    /** Two of its corners are cut off, and the other two are marked. */
    private static void frame(Shapes s, int bright, int deep, float power, float time) {
        int upper = fade(deep, 0.50F * power);
        int lower = fade(deep, 0.72F * power);
        s.quad(0, 0, WIDE - CUT, 0, WIDE - CUT, CUT, 0, CUT, upper);
        s.quad(WIDE - CUT, 0, WIDE, CUT, WIDE - CUT, CUT, WIDE - CUT, CUT, upper);
        s.gradient(0, CUT, WIDE, HIGH - CUT, upper, lower);
        s.quad(CUT, HIGH - CUT, WIDE, HIGH - CUT, WIDE, HIGH, CUT, HIGH, lower);
        s.quad(0, HIGH - CUT, CUT, HIGH - CUT, CUT, HIGH, CUT, HIGH, lower);
        int edge = fade(bright, 0.95F * power);
        s.line(0, 0, WIDE - CUT, 0, 1, edge);
        s.line(WIDE - CUT, 0, WIDE, CUT, 1, edge);
        s.line(WIDE, CUT, WIDE, HIGH, 1, edge);
        s.line(WIDE, HIGH, CUT, HIGH, 1, edge);
        s.line(CUT, HIGH, 0, HIGH - CUT, 1, edge);
        s.line(0, HIGH - CUT, 0, 0, 1, edge);
        s.rect(-1.2F, -1.2F, 20, 1.2F, edge);
        s.rect(-1.2F, -1.2F, 1.2F, 12, edge);
        s.rect(WIDE - 20, HIGH - 1.2F, WIDE + 1.2F, HIGH + 1.2F, edge);
        s.rect(WIDE - 1.2F, HIGH - 12, WIDE + 1.2F, HIGH + 1.2F, edge);
        // A band of light wanders down.
        float y = time * 14 % (HIGH + 40) - 20;
        s.gradient(0.5F, Mth.clamp(y - 14, 0.5F, HIGH - CUT), WIDE - 0.5F, Mth.clamp(y, 0.5F, HIGH - CUT), fade(bright, 0), fade(bright, 0.10F * power));
    }

    private static void gauges(Shapes s, Hologram shown, int bright, float alpha, float lit, float time) {
        s.rect(7, 18, WIDE - 7, 18.6F, fade(bright, 0.6F * alpha));
        float health = shown.maxHealth() <= 0 ? 0 : Mth.clamp(shown.health() / shown.maxHealth(), 0, 1);
        bar(s, 38, health, FastColor.ARGB32.lerp(lit, GREY, health < 0.35F ? RED : AMBER), bright, alpha);
        bar(s, 53, shown.growth() / 100F, bright, bright, alpha);
        // The pulse: slow while it sleeps, and a flat line for one that is not here.
        float left = 8;
        float right = 50;
        float middle = 74;
        s.rect(left, 63, right, 63.5F, fade(bright, 0.35F * alpha));
        s.rect(left, 84.5F, right, 85, fade(bright, 0.35F * alpha));
        float speed = shown.asleep() ? 0.5F : 1.1F;
        float before = middle;
        float head = time * speed * 0.6F % 1;
        for (int i = 0; i <= 42; i++) {
            float along = i / 42F;
            float y = middle - beat(along * 2) * 9 * lit;
            float behind = Mth.positiveModulo(head - along, 1);
            if (i > 0) {
                s.line(left + i - 1, before, left + i, y, 0.9F, fade(bright, alpha * (0.25F + 0.75F * (1 - behind) * (1 - behind))));
            }
            before = y;
        }
        // The floor the figure stands on.
        s.ring(FIGURE_X, FIGURE_FEET, 40, 6, 0.7F, fade(bright, 0.7F * alpha));
        s.ring(FIGURE_X, FIGURE_FEET, 30, 4.2F, 0.5F, fade(bright, 0.35F * alpha));
        s.rect(CUT + 2, 90, WIDE - 7, 90.5F, fade(bright, 0.4F * alpha));
    }

    /** One heartbeat for every whole number. */
    private static float beat(float x) {
        float t = x - (float) Math.floor(x);
        return hill(t, 0.25F, 0.05F) * 0.25F - hill(t, 0.42F, 0.025F) * 0.3F + hill(t, 0.47F, 0.03F) - hill(t, 0.53F, 0.03F) * 0.45F + hill(t, 0.72F, 0.07F) * 0.35F;
    }

    private static float hill(float t, float middle, float width) {
        float d = (t - middle) / width;
        return (float) Math.exp(-d * d);
    }

    private static void bar(Shapes s, float y, float full, int color, int empty, float alpha) {
        int parts = 12;
        for (int i = 0; i < parts; i++) {
            float x = 8 + i * 3.5F;
            boolean on = full * parts > i + 0.01F;
            s.quad(x + 1, y, x + 3.5F, y, x + 2.5F, y + 5, x, y + 5, fade(on ? color : empty, on ? alpha : 0.18F * alpha));
        }
    }

    // --- Words ---

    private static void words(Hologram shown, Matrix4f page, int bright, float alpha, float lit) {
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        int white = fade(FastColor.ARGB32.lerp(lit, GREY, 0xFFFFFFFF), alpha);
        int soft = fade(bright, alpha);
        write(buffers, page, Component.literal(shown.tag()), WIDE - CUT - 28, 8, 0.7F, 30, soft);
        write(buffers, page, Component.literal(shown.name()), 8, 6.5F, 1, WIDE - CUT - 28 - 12, white);
        write(buffers, page, species(shown), 8, 22, 0.65F, 60, soft);
        write(buffers, page, text("health"), 8, 32.5F, 0.5F, 40, soft);
        write(buffers, page, text("growth"), 8, 47.5F, 0.5F, 40, soft);
        Component state = !shown.present() ? text(shown.escaped() ? "escaped" : "away") : text(shown.asleep() ? "asleep" : "awake");
        int stateColor = shown.escaped() ? fade(RED, alpha) : white;
        write(buffers, page, state, 17, 94, 0.65F, 44, stateColor);
        write(buffers, page, text(shown.tracked() ? "tracked" : "untracked"), 63, 94, 0.65F, 44, soft);
        Component chip = shown.chip().equals("none") ? text("no_chip") : Component.translatable("tablet.mantahcorp.status." + shown.chip());
        write(buffers, page, chip, 109, 94, 0.65F, 44, soft);
        buffers.endBatch();
    }

    private static Component species(Hologram shown) {
        ResourceLocation id = ResourceLocation.tryParse(shown.species());
        return id == null ? Component.empty() : BuiltInRegistries.ENTITY_TYPE.get(id).getDescription();
    }

    private static Component text(String key) {
        return Component.translatable("hologram.mantahcorp." + key);
    }

    private static void write(MultiBufferSource buffers, Matrix4f page, Component text, float x, float y, float size, float width, int color) {
        if (FastColor.ARGB32.alpha(color) < 8) {
            return; // The font would take that for a color without transparency.
        }
        Font font = Minecraft.getInstance().font;
        String shortened = font.plainSubstrByWidth(text.getString(), (int) (width / size));
        Matrix4f at = new Matrix4f(page).translate(x, y, 0).scale(size, size, 1);
        font.drawInBatch(shortened, 0, 0, color, false, at, buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
    }

    // --- Colors and shapes ---

    private static int fade(int color, float alpha) {
        return FastColor.ARGB32.color((int) (Mth.clamp(alpha, 0, 1) * 255), color);
    }

    private static float red(int color) {
        return FastColor.ARGB32.red(color) / 255F;
    }

    private static float green(int color) {
        return FastColor.ARGB32.green(color) / 255F;
    }

    private static float blue(int color) {
        return FastColor.ARGB32.blue(color) / 255F;
    }

    /** Flat shapes on a panel, drawn together. */
    private static final class Shapes {
        private static final int STEPS = 48;
        private final Matrix4f page;
        private final BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        private final Vector3f point = new Vector3f();

        Shapes(Matrix4f page) {
            this.page = page;
        }

        private void corner(float x, float y, int color) {
            page.transformPosition(x, y, 0, point);
            builder.addVertex(point.x, point.y, point.z).setColor(color);
        }

        void quad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int color) {
            corner(x1, y1, color);
            corner(x2, y2, color);
            corner(x3, y3, color);
            corner(x4, y4, color);
        }

        void rect(float left, float top, float right, float bottom, int color) {
            quad(left, top, right, top, right, bottom, left, bottom, color);
        }

        void gradient(float left, float top, float right, float bottom, int upper, int lower) {
            corner(left, top, upper);
            corner(right, top, upper);
            corner(right, bottom, lower);
            corner(left, bottom, lower);
        }

        void line(float x1, float y1, float x2, float y2, float width, int color) {
            float dx = x2 - x1;
            float dy = y2 - y1;
            float length = Math.max(0.001F, Mth.sqrt(dx * dx + dy * dy));
            float ox = -dy / length * width / 2;
            float oy = dx / length * width / 2;
            quad(x1 + ox, y1 + oy, x2 + ox, y2 + oy, x2 - ox, y2 - oy, x1 - ox, y1 - oy, color);
        }

        void ring(float x, float y, float rx, float ry, float width, int color) {
            for (int i = 0; i < STEPS; i++) {
                float a = Mth.TWO_PI * i / STEPS;
                float b = Mth.TWO_PI * (i + 1) / STEPS;
                line(x + Mth.cos(a) * rx, y + Mth.sin(a) * ry, x + Mth.cos(b) * rx, y + Mth.sin(b) * ry, width, color);
            }
        }

        void draw() {
            MeshData mesh = builder.build();
            if (mesh == null) {
                return;
            }
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableCull();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            BufferUploader.drawWithShader(mesh);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
        }
    }

    private HologramRenderer() {}
}
