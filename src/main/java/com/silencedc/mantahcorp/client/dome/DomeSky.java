package com.silencedc.mantahcorp.client.dome;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeBuilder;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.DomeShape;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.List;

/**
 * The artificial sky: a wall of display panels just behind the glass, drawn before the world. It fills the
 * depth buffer, so nothing outside the dome is drawn at all while somebody is inside.
 */
public final class DomeSky {
    /** How far behind the glass the panels are if there are bars to see in front of them. Closer than {@link DomeShape#GAP}, the room dug for them. */
    private static final float BEHIND_BARS = 2;
    /** Without bars they are just in front of the wall, so they hide the tunnels behind it. */
    private static final float BEFORE_WALL = -1.1F;
    /** They always keep this distance from the camera. One cannot tell, because they show what is far away. */
    private static final float FROM_CAMERA = 0.15F;
    private static final int AROUND = 96;
    private static final int UPWARD = 24;
    private static final float[] CLOUD_LAYERS = {0.60F, 0.63F, 0.66F, 0.69F};
    private static final int LOWEST_CLOUDS = 14;
    private static final double GLASS_SEEN_FROM = 160;

    @Nullable
    private static ShaderInstance skyShader;
    @Nullable
    private static ShaderInstance cloudShader;
    @Nullable
    private static ShaderInstance glassShader;
    @Nullable
    private static VertexBuffer shell;
    @Nullable
    private static VertexBuffer disc;

    public static void registerShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), MantahCorp.id("dome_sky"), DefaultVertexFormat.POSITION), loaded -> skyShader = loaded);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), MantahCorp.id("dome_clouds"), DefaultVertexFormat.POSITION), loaded -> cloudShader = loaded);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), MantahCorp.id("dome_glass"), DefaultVertexFormat.POSITION), loaded -> glassShader = loaded);
    }

    static void renderSky(DomeView view, ClientLevel level, RenderLevelStageEvent event, float partialTick) {
        if (skyShader == null) {
            return;
        }
        buildMeshes();
        DomeRecord dome = view.dome();
        Vec3 camera = event.getCamera().getPosition();
        float r = dome.shape().radius() + 0.5F;
        float h = dome.shape().height() - dome.shape().wall() + 0.5F;
        float behind = dome.supports() ? BEHIND_BARS : behind(dome.inward(camera).subtract(0, dome.shape().wall(), 0), r, h);
        Vector3f size = new Vector3f(r + behind, h + behind, r + behind);
        ShaderInstance shader = skyShader;
        shared(shader, view, level, camera, partialTick);
        set(shader, "Size", size);
        Vector3f sun = view.sun(partialTick);
        set(shader, "SunDir", sun);
        shader.safeGetUniform("Night").set(Math.clamp(0.25F - sun.y * 2.5F, 0F, 1F));
        shader.safeGetUniform("Power").set(view.power(partialTick));
        float flash = view.flash(level.getGameTime(), partialTick);
        shader.safeGetUniform("Flash").set(flash);
        shader.safeGetUniform("Strike").set((float) view.strike());
        shader.safeGetUniform("Scenery").set((float) scenery(view.climateBefore().preset()), (float) scenery(dome.climate().preset()));
        entrances(shader, dome);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        shader.safeGetUniform("Opened").set(view.opened(level, 0, partialTick), view.opened(level, 1, partialTick));
        shader.safeGetUniform("Noticed").set(view.noticed(0, partialTick), view.noticed(1, partialTick));
        shader.safeGetUniform("Wall").set((float) dome.shape().wall());
        draw(shell, shader, dome, camera, 0, new Vector3f(1, 1, 1), event);
        RenderSystem.enableCull();
    }

    private static float behind(Vec3 camera, float r, float h) {
        double up = Math.max(0, camera.y);
        double reached = Math.sqrt(camera.horizontalDistanceSqr() / (r * r) + up * up / (h * h)); // 1 at the wall.
        return Mth.clamp((float) (reached - 1) * Math.min(r, h) + FROM_CAMERA, BEFORE_WALL, BEHIND_BARS);
    }

    /** The reflections on the glass, for somebody outside. */
    static void renderGlass(DomeRecord dome, ClientLevel level, RenderLevelStageEvent event, float partialTick) {
        Vec3 camera = event.getCamera().getPosition();
        Vec3 center = dome.center().getBottomCenter();
        int radius = dome.shape().radius();
        if (glassShader == null || camera.distanceToSqr(center) > Mth.square(radius + GLASS_SEEN_FROM)
                || !event.getFrustum().isVisible(new AABB(center.x - radius, center.y, center.z - radius, center.x + radius, center.y + dome.shape().height(), center.z + radius))) {
            return;
        }
        buildMeshes();
        ShaderInstance shader = glassShader;
        Vector3f size = new Vector3f(radius + 1.4F, dome.shape().height() - dome.shape().wall() + 1.4F, radius + 1.4F);
        shader.safeGetUniform("Wall").set((float) dome.shape().wall());
        set(shader, "Size", size);
        shader.safeGetUniform("Top").set(DomeBuilder.builtHeight(dome) + 1.5F);
        Vec3 in = dome.inward(camera);
        shader.safeGetUniform("CameraSpot").set((float) in.x, (float) in.y, (float) in.z);
        Vec3 sky = level.getSkyColor(camera, partialTick);
        shader.safeGetUniform("Shine").set((float) sky.x, (float) sky.y, (float) sky.z);
        entrances(shader, dome);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        draw(shell, shader, dome, camera, 0, new Vector3f(1, 1, 1), event);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    private static void buildMeshes() {
        if (shell == null) {
            shell = buildShell();
            disc = buildDisc();
        }
    }

    /** Where the tunnels pass through. */
    private static void entrances(ShaderInstance shader, DomeRecord dome) {
        List<DomeShape.Entrance> tunnels = dome.tunnels();
        for (int i = 0; i < 2; i++) {
            if (i < tunnels.size()) {
                DomeShape.Entrance e = tunnels.get(i);
                shader.safeGetUniform("Entrance" + i).set((float) e.direction().getStepX(), (float) e.direction().getStepZ(), e.half() + 0.5F, (float) e.height());
            } else {
                shader.safeGetUniform("Entrance" + i).set(0F, 0F, 0F, 0F);
            }
        }
    }

    /** Real layers of cloud under the ceiling, so they move against the sky as one walks. */
    static void renderClouds(DomeView view, ClientLevel level, RenderLevelStageEvent event, float partialTick) {
        DomeRecord dome = view.dome();
        if (cloudShader == null || disc == null || dome.shape().height() < LOWEST_CLOUDS) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        ShaderInstance shader = cloudShader;
        shared(shader, view, level, camera, partialTick);
        shader.safeGetUniform("Flash").set(view.flash(level.getGameTime(), partialTick));
        shader.safeGetUniform("Power").set(view.power(partialTick));
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.disableCull();
        boolean above = camera.y - dome.center().getY() > dome.shape().height() * CLOUD_LAYERS[CLOUD_LAYERS.length - 1];
        for (int i = 0; i < CLOUD_LAYERS.length; i++) {
            int layer = above ? i : CLOUD_LAYERS.length - 1 - i; // The far one first.
            float y = dome.shape().height() * CLOUD_LAYERS[layer];
            float reach = (float) dome.shape().edge(y) - 1;
            Vector3f size = new Vector3f(reach, 1, reach);
            set(shader, "Size", size);
            shader.safeGetUniform("Layer").set(layer / (CLOUD_LAYERS.length - 1F));
            draw(disc, shader, dome, camera, y, size, event);
        }
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
    }

    /** Numbers in the shader. */
    private static int scenery(ClimatePreset preset) {
        return switch (preset) {
            case TROPICAL -> 0;
            case RAINFOREST -> 1;
            case DESERT -> 2;
            case ARCTIC -> 3;
            case SWAMP -> 4;
            case REDWOOD -> 5;
        };
    }

    private static void shared(ShaderInstance shader, DomeView view, ClientLevel level, Vec3 camera, float partialTick) {
        Vec3 in = view.dome().inward(camera);
        shader.safeGetUniform("CameraSpot").set((float) in.x, (float) in.y, (float) in.z);
        shader.safeGetUniform("Seconds").set((level.getGameTime() % 72000 + partialTick) / 20F);
        shader.safeGetUniform("Change").set(view.change(partialTick));
        look(shader, "A", view.before(partialTick));
        look(shader, "B", view.after(partialTick));
    }

    private static void look(ShaderInstance shader, String name, Look look) {
        set(shader, "Zenith" + name, look.zenith());
        set(shader, "Horizon" + name, look.horizon());
        set(shader, "Clouds" + name, look.clouds());
        set(shader, "Ground" + name, look.ground());
        shader.safeGetUniform("Air" + name).set(look.cover(), look.haze());
    }

    private static void set(ShaderInstance shader, String name, Vector3f value) {
        shader.safeGetUniform(name).set(value.x, value.y, value.z);
    }

    private static void draw(VertexBuffer mesh, ShaderInstance shader, DomeRecord dome, Vec3 camera, float up, Vector3f size, RenderLevelStageEvent event) {
        Matrix4f place = new Matrix4f(event.getModelViewMatrix())
                .translate((float) (dome.center().getX() + 0.5 - camera.x), (float) (dome.center().getY() + up - camera.y), (float) (dome.center().getZ() + 0.5 - camera.z))
                .scale(size.x, size.y, size.z);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        mesh.bind();
        mesh.drawWithShader(place, event.getProjectionMatrix(), shader);
        VertexBuffer.unbind();
    }

    // --- Shapes, one block large ---

    /** Half a ball on a pipe. The shader makes the pipe as long as the wall, and a good bit longer downward for low ground. */
    private static VertexBuffer buildShell() {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
        for (int i = 0; i < AROUND; i++) {
            for (int j = -1; j < UPWARD; j++) {
                corner(builder, i, j);
                corner(builder, i + 1, j);
                corner(builder, i + 1, j + 1);
                corner(builder, i, j);
                corner(builder, i + 1, j + 1);
                corner(builder, i, j + 1);
            }
        }
        return upload(builder);
    }

    private static void corner(BufferBuilder builder, int i, int j) {
        double around = Math.PI * 2 * i / AROUND;
        double up = Math.PI / 2 * Math.max(0, j) / UPWARD;
        double out = Math.cos(up);
        builder.addVertex((float) (Math.cos(around) * out), j < 0 ? -1 : (float) Math.sin(up), (float) (Math.sin(around) * out));
    }

    private static VertexBuffer buildDisc() {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION);
        for (int i = 0; i < AROUND; i++) {
            double a = Math.PI * 2 * i / AROUND;
            double b = Math.PI * 2 * (i + 1) / AROUND;
            builder.addVertex(0, 0, 0);
            builder.addVertex((float) Math.cos(a), 0, (float) Math.sin(a));
            builder.addVertex((float) Math.cos(b), 0, (float) Math.sin(b));
        }
        return upload(builder);
    }

    private static VertexBuffer upload(BufferBuilder builder) {
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(builder.buildOrThrow());
        VertexBuffer.unbind();
        return buffer;
    }

    private DomeSky() {}
}
