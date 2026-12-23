package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.mixin.CameraAccessor;
import com.silencedc.mantahcorp.mixin.LevelRendererAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * The real view of a camera: the game draws the world once more, from where the camera hangs. That works for
 * every camera in the part of the world this player has loaded. For those farther away there is still the
 * simple picture from the server, see {@link CameraFeedClient}.
 *
 * <p>One camera at most is drawn per frame, and each at most twenty times a second.
 */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
final class LiveFeeds {
    static final int WIDTH = 960;
    static final int HEIGHT = 540;
    /** Milliseconds. */
    private static final long PAUSE = 50;
    private static final long WANTED = 1000;
    private static final long LOOK_AGAIN = 1000;
    /** These draw the world in their own way, which leaves no room for a second view. */
    private static final boolean POSSIBLE = Stream.of("sodium", "embeddium", "iris", "oculus").noneMatch(mod -> ModList.get().isLoaded(mod));

    private static final class Feed {
        final ResourceLocation id;
        final RenderTarget target = new TextureTarget(WIDTH, HEIGHT, false, Minecraft.ON_OSX);
        CameraRecord camera;
        long wantedAt;
        long drawnAt;
        int frames;
        // What the game remembers about a point of view.
        final SectionOcclusionGraph graph = new SectionOcclusionGraph();
        final ObjectArrayList<SectionRenderDispatcher.RenderSection> visible = new ObjectArrayList<>();
        final double[] before = {Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE, Double.MIN_VALUE};
        @Nullable
        ViewArea area;
        long lookedAt;

        Feed(CameraRecord camera) {
            this.camera = camera;
            id = MantahCorp.id("dynamic/live_" + camera.id());
            target.setFilterMode(GL11.GL_LINEAR);
            Minecraft.getInstance().getTextureManager().register(id, new WallScreens.Picture(target));
        }

        void close() {
            graph.waitAndReset(null);
            Minecraft.getInstance().getTextureManager().release(id);
            target.destroyBuffers();
        }
    }

    private static final Map<UUID, Feed> FEEDS = new HashMap<>();
    @Nullable
    private static Feed drawing;
    private static double fov;
    private static boolean broken;
    private static int version;

    /** Says that somebody looks at this camera. True once its live picture can be shown. */
    static boolean watch(CameraRecord camera) {
        if (!isNear(camera)) {
            return false;
        }
        Feed feed = FEEDS.computeIfAbsent(camera.id(), id -> new Feed(camera));
        feed.camera = camera;
        feed.wantedAt = Util.getMillis();
        // The first frames may still miss parts of the world.
        return feed.frames > 3;
    }

    private static boolean isNear(CameraRecord camera) {
        Minecraft mc = Minecraft.getInstance();
        if (!POSSIBLE || broken || mc.level == null || mc.player == null || !mc.level.dimension().location().toString().equals(camera.dimension())) {
            return false;
        }
        int x = SectionPos.blockToSectionCoord(camera.pos().getX());
        int z = SectionPos.blockToSectionCoord(camera.pos().getZ());
        int far = Math.max(Math.abs(x - mc.player.chunkPosition().x), Math.abs(z - mc.player.chunkPosition().z));
        return far < mc.options.getEffectiveRenderDistance() && mc.level.getChunkSource().hasChunk(x, z);
    }

    static ResourceLocation picture(UUID camera) {
        return FEEDS.get(camera).id;
    }

    static boolean isLive(UUID camera) {
        Feed feed = FEEDS.get(camera);
        return feed != null && feed.frames > 3 && Util.getMillis() - feed.wantedAt < WANTED;
    }

    /** Rises with every picture. */
    static int version() {
        return version;
    }

    static boolean isActive() {
        return !FEEDS.isEmpty();
    }

    static boolean isDrawing() {
        return drawing != null;
    }

    /** The camera must not see its own case. */
    static boolean isLookingFrom(BlockPos pos) {
        return drawing != null && drawing.camera.pos().equals(pos);
    }

    static void clear() {
        FEEDS.values().forEach(Feed::close);
        FEEDS.clear();
    }

    /** Before the main view, whose picture is still free to be used. */
    static void drawNext(DeltaTracker time) {
        long now = Util.getMillis();
        FEEDS.values().removeIf(feed -> {
            if (now - feed.wantedAt > WANTED * 5) {
                feed.close();
                return true;
            }
            return false;
        });
        Feed next = null;
        for (Feed feed : FEEDS.values()) {
            if (now - feed.wantedAt < WANTED && now - feed.drawnAt >= PAUSE && isNear(feed.camera) && (next == null || feed.drawnAt < next.drawnAt)) {
                next = feed;
            }
        }
        if (next == null) {
            return;
        }
        next.drawnAt = now;
        try {
            draw(next, time, now);
            next.frames++;
            version++;
        } catch (RuntimeException e) {
            // Perhaps another mod does not allow for it. The simple pictures still work.
            broken = true;
            MantahCorp.LOGGER.error("Live camera pictures are switched off", e);
        }
    }

    private static void draw(Feed feed, DeltaTracker time, long now) {
        Minecraft mc = Minecraft.getInstance();
        LevelRendererAccessor world = (LevelRendererAccessor) mc.levelRenderer;
        CameraAccessor eyes = (CameraAccessor) mc.gameRenderer.getMainCamera();
        RenderTarget main = mc.getMainRenderTarget();
        if (feed.area != world.mantahcorp$viewArea()) {
            feed.area = world.mantahcorp$viewArea();
            feed.graph.waitAndReset(feed.area);
            feed.visible.clear();
            feed.lookedAt = now;
        } else if (now - feed.lookedAt > LOOK_AGAIN) {
            feed.lookedAt = now; // The game only tells its own view when new ground is ready.
            feed.graph.invalidate();
        }

        Vec3 eye = feed.camera.eye();
        float partial = time.getGameTimeDeltaPartialTick(false);
        Entity lens = new Marker(EntityType.MARKER, mc.level);
        lens.moveTo(eye.x, eye.y - Mth.lerp(partial, eyes.mantahcorp$eyeHeightOld(), eyes.mantahcorp$eyeHeight()), eye.z, feed.camera.yaw(), feed.camera.pitch());
        lens.setOldPosAndRot();

        // The picture is a part of the window with the shape of the camera's view.
        double shape = Math.tan(Math.toRadians(CameraRecord.WIDE / 2)) / Math.tan(Math.toRadians(CameraRecord.HIGH / 2));
        double window = (double) main.viewWidth / main.viewHeight;
        fov = window >= shape ? CameraRecord.HIGH : 2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(CameraRecord.WIDE / 2)) / window));
        int wide = window >= shape ? (int) (main.viewHeight * shape) : main.viewWidth;
        int high = window >= shape ? main.viewHeight : (int) (main.viewWidth / shape);
        int left = (main.viewWidth - wide) / 2;
        int low = (main.viewHeight - high) / 2;

        Entity entity = mc.cameraEntity;
        boolean hidden = mc.options.hideGui;
        CameraType type = mc.options.getCameraType();
        HitResult hit = mc.hitResult;
        Entity picked = mc.crosshairPickEntity;
        SectionOcclusionGraph graph = world.mantahcorp$graph();
        ObjectArrayList<SectionRenderDispatcher.RenderSection> visible = world.mantahcorp$visible();
        double[] before = remembered(world);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        drawing = feed;
        try {
            mc.cameraEntity = lens;
            mc.options.hideGui = true; // Also hides the hand, names and the outline of blocks.
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            world.mantahcorp$setGraph(feed.graph);
            world.mantahcorp$setVisible(feed.visible);
            remember(world, feed.before);
            main.bindWrite(true);
            mc.gameRenderer.renderLevel(time);
            System.arraycopy(remembered(world), 0, feed.before, 0, feed.before.length);

            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, feed.target.frameBufferId);
            GlStateManager._glBlitFrameBuffer(left, low, left + wide, low + high, 0, 0, WIDTH, HEIGHT, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            feed.target.bindWrite(true);
            RenderSystem.colorMask(false, false, false, true);
            RenderSystem.clearColor(0, 0, 0, 1);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.colorMask(true, true, true, true);
        } finally {
            drawing = null;
            world.mantahcorp$setGraph(graph);
            world.mantahcorp$setVisible(visible);
            remember(world, before);
            mc.cameraEntity = entity;
            mc.options.hideGui = hidden;
            mc.options.setCameraType(type);
            mc.hitResult = hit;
            mc.crosshairPickEntity = picked;
            RenderSystem.setProjectionMatrix(projection, sorting);
            main.bindWrite(true);
            RenderSystem.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            // The main view has to know at once where it is again.
            if (entity != null && mc.level != null) {
                mc.gameRenderer.getMainCamera().setup(mc.level, entity, !type.isFirstPerson(), type.isMirrored(), partial);
            }
        }
    }

    private static double[] remembered(LevelRendererAccessor world) {
        return new double[]{world.mantahcorp$prevCamX(), world.mantahcorp$prevCamY(), world.mantahcorp$prevCamZ(), world.mantahcorp$prevCamRotX(), world.mantahcorp$prevCamRotY()};
    }

    private static void remember(LevelRendererAccessor world, double[] values) {
        world.mantahcorp$setPrevCamX(values[0]);
        world.mantahcorp$setPrevCamY(values[1]);
        world.mantahcorp$setPrevCamZ(values[2]);
        world.mantahcorp$setPrevCamRotX(values[3]);
        world.mantahcorp$setPrevCamRotY(values[4]);
    }

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (drawing != null) {
            event.setFOV(fov);
        }
    }

    private LiveFeeds() {}
}
