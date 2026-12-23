package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * The pictures on walls of monitors. A wall of any size is one picture, painted off screen and only when
 * something on it changed, at most one per frame. In between it costs one textured rectangle.
 */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
final class WallScreens {
    /** Milliseconds. */
    private static final long PAUSE = 250;
    private static final long SEEN = 1000;
    private static final long FORGET = 10000;
    private static int walls;

    private static final class Wall {
        final ResourceLocation id = MantahCorp.id("dynamic/wall_" + walls++);
        int blocksWide;
        int blocksHigh;
        int width;
        int height;
        int sharpness;
        RenderTarget target;
        CenterView view;
        ScreenState state;
        long seenAt;
        long paintedAt;
        int painted = Integer.MIN_VALUE;

        void close() {
            if (target != null) {
                Minecraft.getInstance().getTextureManager().release(id);
                target.destroyBuffers();
                target = null;
                view.close();
            }
        }
    }

    /** Lets a render target be used like any other texture. */
    private static final class Picture extends AbstractTexture {
        private final RenderTarget target;

        Picture(RenderTarget target) {
            this.target = target;
        }

        @Override
        public int getId() {
            return target.getColorTextureId();
        }

        @Override
        public void load(ResourceManager manager) {}

        @Override
        public void releaseId() {}
    }

    private static final Map<BlockPos, Wall> WALLS = new HashMap<>();

    /** The picture for a screen, or null while there is none yet. Called whenever the screen is drawn. */
    static ResourceLocation picture(ScreenBlockEntity screen) {
        Wall wall = WALLS.computeIfAbsent(screen.getBlockPos(), pos -> new Wall());
        wall.seenAt = Util.getMillis();
        wall.state = screen.state();
        if (wall.blocksWide != screen.width() || wall.blocksHigh != screen.height()) {
            wall.close();
            wall.blocksWide = screen.width();
            wall.blocksHigh = screen.height();
            double units = CenterLayout.unitsPerBlock(wall.blocksWide, wall.blocksHigh);
            wall.width = (int) Math.round(wall.blocksWide * units);
            wall.height = (int) Math.round(wall.blocksHigh * units);
            wall.sharpness = CenterLayout.sharpness(wall.width, wall.height);
            wall.painted = Integer.MIN_VALUE;
        }
        return wall.target == null ? null : wall.id;
    }

    static void clear() {
        WALLS.values().forEach(Wall::close);
        WALLS.clear();
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        long now = Util.getMillis();
        if (WALLS.values().stream().anyMatch(wall -> now - wall.seenAt < SEEN && wall.view != null && wall.view.showsMap())) {
            TrackingClient.readTerrain();
        }
        WALLS.values().removeIf(wall -> {
            if (now - wall.seenAt > FORGET) {
                wall.close();
                return true;
            }
            return false;
        });
    }

    /** Before the world is drawn, because nothing else is being drawn then. */
    @SubscribeEvent
    static void onFrame(RenderFrameEvent.Pre event) {
        if (WALLS.isEmpty() || Minecraft.getInstance().level == null) {
            return;
        }
        long now = Util.getMillis();
        Wall next = null;
        int wanted = 0;
        for (Wall wall : WALLS.values()) {
            if (now - wall.seenAt > SEEN || now - wall.paintedAt < PAUSE || next != null && next.paintedAt <= wall.paintedAt) {
                continue;
            }
            int look = look(wall, now);
            if (look != wall.painted) {
                next = wall;
                wanted = look;
            }
        }
        if (next != null) {
            next.painted = wanted;
            next.paintedAt = now;
            paint(next);
        }
    }

    /** Changes whenever the picture would. */
    private static int look(Wall wall, long now) {
        int look = wall.state.hashCode() * 31 + CenterClient.version();
        if (wall.state.page() == ScreenState.Page.CAMERAS) {
            look = look * 31 + CameraFeedClient.version();
        }
        // New ground on the map, and pictures that are no longer live.
        return look * 31 + (int) (now / 3000);
    }

    private static void paint(Wall wall) {
        Minecraft minecraft = Minecraft.getInstance();
        if (wall.target == null) {
            wall.target = new TextureTarget(wall.width * wall.sharpness, wall.height * wall.sharpness, true, Minecraft.ON_OSX);
            wall.target.setFilterMode(GL11.GL_LINEAR);
            minecraft.getTextureManager().register(wall.id, new Picture(wall.target));
            wall.view = new CenterView(wall.state, Component.empty());
        }
        wall.view.show(wall.state);
        wall.target.setClearColor(0, 0, 0, 1);
        wall.target.clear(Minecraft.ON_OSX);
        wall.target.bindWrite(true);
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, wall.width, wall.height, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.translation(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
        int sharpness = wall.sharpness;
        int high = wall.height;
        try {
            wall.view.draw(graphics, wall.width, wall.height, -1000, -1000, false, new CenterView.Clip() {
                @Override
                public void begin(int left, int top, int right, int bottom) {
                    graphics.flush();
                    RenderSystem.enableScissor(left * sharpness, (high - bottom) * sharpness, Math.max(0, right - left) * sharpness, Math.max(0, bottom - top) * sharpness);
                }

                @Override
                public void end() {
                    graphics.flush();
                    RenderSystem.disableScissor();
                }
            });
            graphics.flush();
        } finally {
            RenderSystem.disableScissor();
            // What is half transparent must not let the wall shine through.
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.colorMask(true, true, true, true);
            stack.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            minecraft.getMainRenderTarget().bindWrite(true);
        }
    }

    private WallScreens() {}
}
