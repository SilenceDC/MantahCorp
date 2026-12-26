package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.network.TrackingPayloads.ShowCollar;
import com.silencedc.mantahcorp.tracking.AreaProfile;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.DinosaurProfile;
import com.silencedc.mantahcorp.tracking.Hologram;
import com.silencedc.mantahcorp.vehicle.ConvoyView;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Entry points for messages from the server and for other screens. */
public final class TrackingClient {
    public static void openDinosaur(UUID id) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new ProfileScreen(id, minecraft.screen));
    }

    public static void openArea(UUID id) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new AreaScreen(id, minecraft.screen));
    }

    public static void collar(ShowCollar shown) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof CollarScreen screen && screen.isAbout(shown)) {
            screen.show(shown);
        } else {
            minecraft.setScreen(new CollarScreen(minecraft.screen, shown));
        }
    }

    public static void openConvoy() {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.setScreen(new ConvoyScreen(minecraft.screen));
    }

    public static void showConvoy(ConvoyView view) {
        if (Minecraft.getInstance().screen instanceof ConvoyScreen screen) {
            screen.show(view);
        }
    }

    public static void plan(BlockPos from, BlockPos to, String name) {
        Minecraft.getInstance().setScreen(new BoundaryScreen(from, to, name));
    }

    public static void show(Optional<DinosaurProfile> profile) {
        if (Minecraft.getInstance().screen instanceof ProfileScreen screen) {
            screen.show(profile);
        }
    }

    public static void showArea(Optional<AreaProfile> profile) {
        if (Minecraft.getInstance().screen instanceof AreaScreen screen) {
            screen.show(profile);
        }
    }

    public static void holograms(UUID dome, List<Hologram> holograms) {
        HologramPanels.show(dome, holograms);
    }

    public static void boundaries(List<Boundary> boundaries) {
        BoundaryView.show(boundaries);
    }

    /** Called while a map is on the screen. */
    public static void readTerrain() {
        readTerrain(TerrainMap.SURFACE);
    }

    public static void readTerrain(int level) {
        TerrainMap.tick(level);
    }

    private TrackingClient() {}
}
