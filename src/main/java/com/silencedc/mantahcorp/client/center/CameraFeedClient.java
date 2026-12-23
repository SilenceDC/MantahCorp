package com.silencedc.mantahcorp.client.center;

import com.mojang.blaze3d.platform.NativeImage;
import com.silencedc.mantahcorp.MantahCorp;
import com.silencedc.mantahcorp.center.FeedPicture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The last picture of every camera that is watched. */
final class CameraFeedClient {
    /** Without a new one for this long, the picture is no longer shown as live. */
    private static final long FRESH = 4000;

    private static final class Feed {
        final ResourceLocation id;
        final DynamicTexture texture = new DynamicTexture(FeedPicture.WIDTH, FeedPicture.HEIGHT, false);
        long arrived;

        Feed(UUID camera) {
            id = MantahCorp.id("dynamic/camera_" + camera);
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
    }

    private static final Map<UUID, Feed> FEEDS = new HashMap<>();
    private static int version;

    static void show(UUID camera, byte[] dots) {
        if (dots.length != FeedPicture.WIDTH * FeedPicture.HEIGHT) {
            return;
        }
        Feed feed = FEEDS.computeIfAbsent(camera, Feed::new);
        NativeImage image = feed.texture.getPixels();
        for (int i = 0; image != null && i < dots.length; i++) {
            int color = FeedPicture.color(dots[i]);
            image.setPixelRGBA(i % FeedPicture.WIDTH, i / FeedPicture.WIDTH, color & 0xFF00FF00 | (color & 0xFF) << 16 | color >> 16 & 0xFF);
        }
        feed.texture.upload();
        feed.arrived = Util.getMillis();
        version++;
    }

    /** Rises with every picture. */
    static int version() {
        return version;
    }

    static boolean isLive(UUID camera) {
        Feed feed = FEEDS.get(camera);
        return feed != null && Util.getMillis() - feed.arrived < FRESH;
    }

    static ResourceLocation picture(UUID camera) {
        return FEEDS.get(camera).id;
    }

    static void clear() {
        FEEDS.values().forEach(feed -> Minecraft.getInstance().getTextureManager().release(feed.id));
        FEEDS.clear();
    }

    private CameraFeedClient() {}
}
