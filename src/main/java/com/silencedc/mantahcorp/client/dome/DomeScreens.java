package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.client.tablet.TabletScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

import java.util.UUID;

/** Opens the screens for domes. */
public final class DomeScreens {
    public static void climate(UUID id) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientDomes.dome(id).ifPresent(dome -> minecraft.setScreen(
                new ClimateScreen(dome, minecraft.screen instanceof TabletScreen tablet ? tablet : null)));
    }

    public static void planner(BlockPos center, String name, Direction facing) {
        Minecraft.getInstance().setScreen(new PlannerScreen(center, name, facing));
    }

    /** Opens the plan whose outline is still shown, if there is one. */
    public static void resumePlan() {
        DomePreview.resume().ifPresent(screen -> Minecraft.getInstance().setScreen(screen));
    }

    private DomeScreens() {}
}
