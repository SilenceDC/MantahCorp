package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.ScreenBlock;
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
    private static final long PAUSE_LIVE = 45;
    private static final long PAUSE_POINTED = 14;
    /** So long the player who changed something sees that, until the server has it too. */
    private static final long LEAD = 1500;
    private static final long SEEN = 1000;
    private static final long FORGET = 10000;
    private static int walls;

    static final class Wall {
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
        long leadsUntil;
        int touched;

        /** Something changed that only this player sees yet. */
        void touch() {
            touched++;
        }

        void lead() {
            leadsUntil = Util.getMillis() + LEAD;
        }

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
    static final class Picture extends AbstractTexture {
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

    static Wall wall(BlockPos corner) {
        return WALLS.get(corner);
    }

    static boolean isAnySeen() {
        return !WALLS.isEmpty();
    }

    /** The screen a piece belongs to, among those that were drawn lately. */
    static ScreenBlockEntity screenAt(BlockPos piece) {
        var level = Minecraft.getInstance().level;
        if (level == null || piece == null) {
            return null;
        }
        for (BlockPos corner : WALLS.keySet()) {
            if (level.getBlockEntity(corner) instanceof ScreenBlockEntity screen && screen.getBlockState().getValue(ScreenBlock.CORNER) && screen.contains(piece)) {
                return screen;
            }
        }
        return null;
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
        if (Minecraft.getInstance().level == null) {
            return;
        }
        if (LiveFeeds.isActive()) {
            LiveFeeds.drawNext(event.getPartialTick());
        }
        WallPointer.aim(event.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (WALLS.isEmpty()) {
            return;
        }
        long now = Util.getMillis();
        Wall next = null;
        int wanted = 0;
        for (Map.Entry<BlockPos, Wall> entry : WALLS.entrySet()) {
            Wall wall = entry.getValue();
            boolean pointed = WallPointer.pointsAt(entry.getKey());
            long pause = pointed ? PAUSE_POINTED : wall.state.page() == ScreenState.Page.CAMERAS && LiveFeeds.isActive() ? PAUSE_LIVE : PAUSE;
            if (now - wall.seenAt > SEEN || now - wall.paintedAt < pause || next != null && next.paintedAt <= wall.paintedAt) {
                continue;
            }
            int look = look(wall, now);
            if (look != wall.painted) {
                next = wall;
                wanted = look;
                if (pointed) {
                    break; // Whoever points must not wait for the others.
                }
            }
        }
        if (next != null) {
            next.painted = wanted;
            next.paintedAt = now;
            paint(next, WallPointer.pointsAt(corner(next)));
        }
    }

    private static BlockPos corner(Wall wall) {
        return WALLS.entrySet().stream().filter(entry -> entry.getValue() == wall).map(Map.Entry::getKey).findFirst().orElseThrow();
    }

    /** Changes whenever the picture would. */
    private static int look(Wall wall, long now) {
        int look = wall.state.hashCode() * 31 + CenterClient.version();
        if (wall.state.page() == ScreenState.Page.CAMERAS) {
            look = (look * 31 + CameraFeedClient.version()) * 31 + LiveFeeds.version();
        }
        // New ground on the map, and pictures that are no longer live.
        return (look * 31 + (int) (now / 3000)) * 31 + wall.touched;
    }

    private static void paint(Wall wall, boolean pointed) {
        Minecraft minecraft = Minecraft.getInstance();
        if (wall.target == null) {
            wall.target = new TextureTarget(wall.width * wall.sharpness, wall.height * wall.sharpness, true, Minecraft.ON_OSX);
            wall.target.setFilterMode(GL11.GL_LINEAR);
            minecraft.getTextureManager().register(wall.id, new Picture(wall.target));
            wall.view = new CenterView(wall.state, Component.empty());
        }
        if (Util.getMillis() > wall.leadsUntil) {
            wall.view.show(wall.state);
        }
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
            wall.view.draw(graphics, wall.width, wall.height, pointed ? WallPointer.x() : -1000, pointed ? WallPointer.y() : -1000, WallPointer.mayUse(), new CenterView.Clip() {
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
            if (pointed) {
                pointer(graphics, (int) WallPointer.x(), (int) WallPointer.y());
            }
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

    /** An arrow, white with a dark edge. */
    private static void pointer(GuiGraphics graphics, int x, int y) {
        for (int row = 0; row < 10; row++) {
            int wide = row < 8 ? row + 1 : 3;
            graphics.fill(x - 1, y + row - 1, x + wide + 1, y + row + 1, 0xFF0B0E11);
        }
        for (int row = 0; row < 9; row++) {
            graphics.fill(x, y + row, x + (row < 7 ? row + 1 : 2), y + row + 1, 0xFFFFFFFF);
        }
    }

    private WallScreens() {}
}
