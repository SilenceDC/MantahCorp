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

    public static void open(BlockPos console, int width, int height, ScreenState state) {
        Minecraft.getInstance().setScreen(new CenterScreen(console, width, height, state));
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
        return CameraFeedClient.isLive(camera);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        overview = null;
        CameraFeedClient.clear();
        WallScreens.clear();
    }

    private CenterClient() {}
}
