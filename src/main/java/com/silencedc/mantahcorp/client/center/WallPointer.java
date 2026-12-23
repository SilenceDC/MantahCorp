package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.ConsoleBlock;
import com.silencedc.mantahcorp.center.ScreenBlock;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.infrastructure.BuilderToolItem;
import com.silencedc.mantahcorp.network.CenterPayloads;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.Set;

/**
 * Works a wall of monitors right where it hangs, without a window. Whoever looks at one points at it with
 * the crosshair, clicks, drags, scrolls and types. At a console the mouse moves a pointer on the wall instead
 * of the head, until Shift. Sneaking, or a tool or monitor in the hand, leaves the blocks to be built with.
 */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class WallPointer {
    private static final double REACH = 24;
    private static final double SEAT = 4;
    private static final int LEAST_PAUSE = 3;
    private static final int SAY_SO = 20;
    private static final double TURN = 0.18;
    /** The game takes this share of a movement of the mouse. */
    private static final double MOUSE = 0.15;
    /** Milliseconds. */
    private static final float ZOOM_TIME = 450;
    private static final double MARGIN = 1.12;
    private static final Set<ResourceLocation> HIDDEN = Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.SELECTED_ITEM_NAME,
            VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL, VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.AIR_LEVEL,
            VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.EXPERIENCE_LEVEL);

    /** The lowest corner of the screen that is pointed at. */
    @Nullable
    private static BlockPos screen;
    /** The console somebody sits at. */
    @Nullable
    private static BlockPos console;
    private static boolean turning;
    /** The pointer starts in the middle, as soon as the wall is drawn. */
    private static boolean placed;
    /** From 0 to 1, how close the screen has come, and when that was worked out. */
    private static float zoom;
    private static long zoomedAt;
    private static double closeUp;
    private static double x;
    private static double y;
    private static int held = -1;
    private static double fromX;
    private static double fromY;
    private static boolean dragged;
    @Nullable
    private static ScreenState told;
    private static int ticks;
    private static int toldAt;

    /** Somebody sat down at a console. */
    static void sit(BlockPos console, BlockPos screen) {
        leaveWall();
        WallPointer.console = console;
        WallPointer.screen = screen;
        turning = true;
        placed = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(Component.translatable("message.mantahcorp.center.sitting", mc.options.keyShift.getTranslatedKeyMessage()), true);
        }
    }

    public static boolean isSitting() {
        return console != null;
    }

    /** What is pointed at, for tests that press buttons. */
    @Nullable
    public static CenterView view() {
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        return wall == null ? null : wall.view;
    }

    /** For tests: puts the pointer somewhere, in shares of the screen. */
    public static void point(double right, double down) {
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        if (wall != null) {
            x = right * wall.width;
            y = down * wall.height;
            wall.touch();
        }
    }

    public static void leave() {
        leaveWall();
        if (console != null) {
            console = null;
            PacketDistributor.sendToServer(CenterPayloads.Leave.INSTANCE);
        }
    }

    private static void leaveWall() {
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        if (wall != null && wall.view != null) {
            tell(wall, true);
            wall.view.quiet();
            wall.touch();
        }
        screen = null;
        told = null;
        held = -1;
    }

    /**
     * After anything was done on the wall. From now on this player's version counts, or the next picture would
     * already show the old page again, before the server has even heard of the new one.
     */
    public static void changed() {
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        if (wall != null && wall.view != null) {
            wall.touch();
            if (!wall.view.state().equals(wall.state)) {
                wall.lead();
            }
        }
    }

    static boolean pointsAt(BlockPos corner) {
        return corner.equals(screen);
    }

    static double x() {
        return x;
    }

    static double y() {
        return y;
    }

    /** Every frame, before walls are painted. */
    static void aim(float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.screen != null) {
            if (console == null) {
                leaveWall();
            }
            return;
        }
        if (console != null) {
            if (turning) {
                turnTo(player);
            }
            WallScreens.Wall wall = WallScreens.wall(screen);
            if (!placed && wall != null) {
                placed = true;
                move(wall.width / 2.0, wall.height / 2.0);
            }
            return;
        }
        double[] at = mayPoint(player) ? find(player, partial) : null;
        if (at == null) {
            leaveWall();
        } else if (Math.abs(at[0] - x) + Math.abs(at[1] - y) > 0.2) {
            move(at[0], at[1]);
        }
    }

    private static boolean mayPoint(LocalPlayer player) {
        ItemStack tool = player.getMainHandItem();
        boolean builds = tool.getItem() instanceof BuilderToolItem || tool.getItem() instanceof BlockItem block && (block.getBlock() instanceof ScreenBlock || block.getBlock() instanceof ConsoleBlock);
        return !player.isShiftKeyDown() && !player.isSpectator() && !builds && mayUse();
    }

    static boolean mayUse() {
        return CenterClient.overview() != null && CenterClient.overview().access().allows(AccessLevel.STAFF);
    }

    /** Looks for a screen in front of the crosshair and sets it. Returns the place on it. */
    private static double @Nullable [] find(LocalPlayer player, float partial) {
        if (!WallScreens.isAnySeen()) {
            return null;
        }
        Vec3 eye = player.getEyePosition(partial);
        Vec3 look = player.getViewVector(partial);
        BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK || !(player.level().getBlockState(hit.getBlockPos()).getBlock() instanceof ScreenBlock)) {
            return null;
        }
        ScreenBlockEntity found = WallScreens.screenAt(hit.getBlockPos());
        if (found == null || !found.isPowered() || hit.getDirection() != found.facing()) {
            return null;
        }
        if (!found.getBlockPos().equals(screen)) {
            leaveWall();
            screen = found.getBlockPos().immutable();
        }
        WallScreens.Wall wall = WallScreens.wall(screen);
        Direction right = ScreenBlock.right(found.facing());
        Vec3 at = hit.getLocation().subtract(screen.getCenter());
        double along = at.x * right.getStepX() + at.z * right.getStepZ() + 0.5;
        double up = at.y + 0.5;
        double rim = ScreenRenderer.RIM;
        return wall == null ? null : new double[]{Mth.clamp((along - rim) / (found.width() - 2 * rim), 0, 0.9999) * wall.width,
                Mth.clamp(1 - (up - rim) / (found.height() - 2 * rim), 0, 0.9999) * wall.height};
    }

    private static void turnTo(LocalPlayer player) {
        if (!(player.level().getBlockEntity(screen) instanceof ScreenBlockEntity wall)) {
            return;
        }
        Vec3 to = middle(wall).subtract(player.getEyePosition());
        float yaw = Mth.wrapDegrees((float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90 - player.getYRot());
        float pitch = (float) (-Mth.atan2(to.y, to.horizontalDistance()) * Mth.RAD_TO_DEG) - player.getXRot();
        player.turn(yaw * TURN / MOUSE, pitch * TURN / MOUSE);
        turning = Math.abs(yaw) + Math.abs(pitch) > 0.5;
    }

    /** From the mouse. True if that was for a pointer on a wall. */
    public static boolean moved(double right, double down) {
        Minecraft mc = Minecraft.getInstance();
        WallScreens.Wall wall = console == null || screen == null || mc.screen != null ? null : WallScreens.wall(screen);
        if (wall == null) {
            return false;
        }
        if (right != 0 || down != 0) {
            double speed = (0.4 + 1.2 * mc.options.sensitivity().get()) * Math.max(wall.width, wall.height) / 1600;
            move(Mth.clamp(x + right * speed, 0, wall.width - 0.01), Mth.clamp(y + down * speed, 0, wall.height - 0.01));
        }
        return true;
    }

    private static void move(double toX, double toY) {
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        if (wall != null && wall.view != null && held >= 0) {
            dragged |= Math.abs(toX - fromX) + Math.abs(toY - fromY) > 3;
            if (dragged) {
                wall.view.drag(fromX, fromY, toX, toY, toX - x, toY - y, held);
                changed();
            }
        }
        x = toX;
        y = toY;
        if (wall != null) {
            wall.touch();
        }
    }

    // --- Sitting ---

    /** At a console the screen comes closer, until it fills the view. */
    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        Minecraft mc = Minecraft.getInstance();
        if (LiveFeeds.isDrawing() || mc.player == null || mc.level == null) {
            return;
        }
        long now = Util.getMillis();
        float step = (float) Math.min(1, (now - zoomedAt) / ZOOM_TIME);
        zoomedAt = now;
        if (console != null && mc.level.getBlockEntity(screen) instanceof ScreenBlockEntity wall) {
            zoom = Math.min(1, zoom + step);
            double away = Math.max(0.5, middle(wall).distanceTo(mc.player.getEyePosition()));
            double shape = (double) mc.getWindow().getWidth() / Math.max(1, mc.getWindow().getHeight());
            closeUp = 2 * Math.toDegrees(Math.atan(Math.max(wall.height(), wall.width() / shape) / 2 * MARGIN / away));
        } else {
            zoom = Math.max(0, zoom - step);
        }
        if (zoom > 0 && closeUp < event.getFOV()) {
            event.setFOV(Mth.lerp(zoom * zoom * (3 - 2 * zoom), event.getFOV(), closeUp));
        }
    }

    @SubscribeEvent
    static void onHand(RenderHandEvent event) {
        event.setCanceled(event.isCanceled() || console != null);
    }

    /** The pointer on the wall is enough, and nothing may cover the buttons at the bottom. */
    @SubscribeEvent
    static void onLayer(RenderGuiLayerEvent.Pre event) {
        if (console != null && HIDDEN.contains(event.getName())) {
            event.setCanceled(true);
        }
    }

    private static Vec3 middle(ScreenBlockEntity wall) {
        Direction right = ScreenBlock.right(wall.facing());
        return wall.getBlockPos().getCenter().add((wall.width() - 1) / 2.0 * right.getStepX(), (wall.height() - 1) / 2.0, (wall.width() - 1) / 2.0 * right.getStepZ());
    }

    // --- Buttons and keys ---

    @SubscribeEvent
    static void onButton(InputEvent.MouseButton.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        CenterView view = view();
        if (view == null || mc.screen != null || !mc.mouseHandler.isMouseGrabbed() || event.getButton() > 1) {
            return;
        }
        if (event.getAction() == GLFW.GLFW_PRESS) {
            press(event.getButton());
            event.setCanceled(true);
        } else if (event.getAction() == GLFW.GLFW_RELEASE && held == event.getButton()) {
            release();
            event.setCanceled(true);
        }
    }

    public static void press(int button) {
        CenterView view = view();
        if (view == null) {
            return;
        }
        held = button;
        fromX = x;
        fromY = y;
        dragged = false;
        view.press(x, y, button, Screen.hasControlDown());
        if (view.isTyping()) {
            KeyMapping.releaseAll();
        }
        changed();
    }

    public static void release() {
        CenterView view = view();
        if (view != null && held >= 0) {
            view.release(fromX, fromY, x, y, held, dragged, Screen.hasControlDown());
            changed();
        }
        held = -1;
    }

    @SubscribeEvent
    static void onScroll(InputEvent.MouseScrollingEvent event) {
        CenterView view = view();
        if (view != null && Minecraft.getInstance().screen == null) {
            view.scroll(x, y, event.getScrollDeltaY());
            changed();
            event.setCanceled(true);
        }
    }

    private static boolean isTyping() {
        CenterView view = view();
        return view != null && Minecraft.getInstance().screen == null && view.isTyping();
    }

    /** From the keyboard. True if a field on the wall took it. */
    public static boolean typed(int key) {
        if (!isTyping()) {
            return false;
        }
        view().type(key);
        changed();
        return true;
    }

    public static boolean typedLetter(int letter) {
        if (!isTyping()) {
            return false;
        }
        for (char part : Character.toChars(letter)) {
            view().type(part);
        }
        changed();
        return true;
    }

    // --- Telling the server ---

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        ticks++;
        Minecraft mc = Minecraft.getInstance();
        if (console != null && (mc.player == null || mc.level == null || mc.screen == null && !isTyping() && mc.options.keyShift.isDown()
                || mc.player.distanceToSqr(console.getCenter()) > SEAT * SEAT || !(mc.level.getBlockState(console).getBlock() instanceof ConsoleBlock)
                || !(mc.level.getBlockEntity(screen) instanceof ScreenBlockEntity))) {
            if (mc.player == null) {
                console = null;
                leaveWall();
            } else {
                leave();
            }
            return;
        }
        WallScreens.Wall wall = screen == null ? null : WallScreens.wall(screen);
        if (wall != null && wall.view != null) {
            wall.view.tick();
            if (wall.view.isTyping() && ticks % 10 == 0) {
                wall.touch();
            }
            tell(wall, false);
        }
    }

    private static void tell(WallScreens.Wall wall, boolean now) {
        if (told == null) {
            told = wall.view.state();
        }
        boolean changed = !wall.view.state().equals(told);
        if (changed) {
            wall.lead();
        }
        boolean due = console != null && ticks - toldAt >= SAY_SO;
        if (!due && (!changed || !now && ticks - toldAt < LEAST_PAUSE) || Minecraft.getInstance().getConnection() == null) {
            return;
        }
        told = wall.view.state();
        toldAt = ticks;
        PacketDistributor.sendToServer(console != null ? new CenterPayloads.Working(console, told) : new CenterPayloads.Touch(screen, told));
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        console = null;
        screen = null;
        told = null;
        held = -1;
    }

    private WallPointer() {}
}
