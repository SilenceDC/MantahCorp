package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** Entry points for messages from the command center. */
@EventBusSubscriber(modid = MantahCorp.MOD_ID, value = Dist.CLIENT)
public final class CenterClient {
    @Nullable
    private static Overview overview;
    private static int version;

    /** In a window of its own, or on the wall itself. */
    public static void open(BlockPos console, BlockPos screen, int width, int height, ScreenState state, boolean window) {
        if (window) {
            Minecraft.getInstance().setScreen(new CenterScreen(console, width, height, state));
        } else {
            WallPointer.sit(console, screen);
        }
    }

    public static void show(Overview update) {
        overview = update;
        version++;
    }

    public static void feed(UUID camera, byte[] dots) {
        CameraFeedClient.show(camera, dots);
    }

    /** Null until the server sent one, and in another dimension than the one it is about. */
    @Nullable
    static Overview overview() {
        Minecraft minecraft = Minecraft.getInstance();
        return overview != null && minecraft.level != null && minecraft.level.dimension().location().toString().equals(overview.dimension()) ? overview : null;
    }

    /** Rises with every update. */
    static int version() {
        return version;
    }

    /** True if there is something to show, for the tour that takes pictures. */
    public static boolean isLoaded() {
        return overview() != null;
    }

    public static boolean isWatching(UUID camera) {
        return LiveFeeds.isLive(camera) || CameraFeedClient.isLive(camera);
    }

    /** True if it is the real view and not the simple picture from the server. */
    public static boolean isRealView(UUID camera) {
        return LiveFeeds.isLive(camera);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        overview = null;
        CameraFeedClient.clear();
        WallScreens.clear();
        LiveFeeds.clear();
    }

    private CenterClient() {}
}
