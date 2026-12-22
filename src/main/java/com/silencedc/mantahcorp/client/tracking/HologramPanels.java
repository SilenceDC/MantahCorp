package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.PanelRow;
import com.silencedc.mantahcorp.tracking.Hologram;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The panels in the sky of the dome around the player, and everything about them that moves gradually. */
public final class HologramPanels {
    private static final float UNFOLD_TIME = 24;
    private static final float WARM_UP_TIME = 14;
    /** Ticks between one panel and the next when they unfold. */
    private static final int ONE_BY_ONE = 5;

    static final class Panel {
        Hologram shown;
        double angle;
        private double oldAngle;
        private float unfolded;
        private float wasUnfolded;
        private float lit;
        private float wasLit;
        private int waits;
        private boolean wanted = true;

        float unfolded(float partialTick) {
            float t = Mth.lerp(partialTick, wasUnfolded, unfolded);
            return t * t * (3 - 2 * t);
        }

        /** 1 for a dinosaur that is here, 0 for one that is not. */
        float lit(float partialTick) {
            return Mth.lerp(partialTick, wasLit, lit);
        }

        double angle(float partialTick) {
            return Mth.lerp(partialTick, oldAngle, angle);
        }
    }

    @Nullable
    private static UUID dome;
    private static final Map<UUID, Panel> PANELS = new LinkedHashMap<>();

    static void show(UUID id, List<Hologram> holograms) {
        if (!id.equals(dome)) {
            dome = id;
            PANELS.clear();
        }
        PANELS.values().forEach(panel -> panel.wanted = false);
        int fresh = 0;
        for (Hologram hologram : holograms) {
            Panel panel = PANELS.get(hologram.dinosaur());
            if (panel == null) {
                panel = new Panel();
                panel.angle = Double.NaN;
                panel.waits = ONE_BY_ONE * fresh++;
                panel.lit = hologram.present() ? 1 : 0;
                panel.wasLit = panel.lit;
                PANELS.put(hologram.dinosaur(), panel);
            }
            panel.shown = hologram;
            panel.wanted = true;
        }
    }

    static void clear() {
        dome = null;
        PANELS.clear();
        HologramFigures.clear();
    }

    /** Called every tick for the dome around the camera. */
    public static void tick(DomeRecord inside) {
        if (!inside.id().equals(dome)) {
            return;
        }
        PANELS.values().removeIf(panel -> !panel.wanted && panel.unfolded <= 0);
        List<Panel> wanted = new ArrayList<>(PANELS.values().stream().filter(panel -> panel.wanted).toList());
        // The server sends them by number, and so do their tags.
        wanted.sort(Comparator.comparing((Panel panel) -> panel.shown.tag().length()).thenComparing(panel -> panel.shown.tag()));
        List<PanelRow.Place> places = places(inside, wanted.size());
        for (int i = 0; i < wanted.size(); i++) {
            Panel panel = wanted.get(i);
            double goal = places.get(i).angle();
            if (Double.isNaN(panel.angle)) {
                panel.angle = goal;
            }
            panel.oldAngle = panel.angle;
            panel.angle += (goal - panel.angle) * 0.12;
        }
        for (Panel panel : PANELS.values()) {
            panel.wasUnfolded = panel.unfolded;
            panel.wasLit = panel.lit;
            if (panel.waits > 0) {
                panel.waits--;
                continue;
            }
            if (!panel.wanted) {
                panel.oldAngle = panel.angle;
            }
            panel.unfolded = Mth.clamp(panel.unfolded + (panel.wanted ? 1 : -1) / UNFOLD_TIME, 0, 1);
            panel.lit = Mth.clamp(panel.lit + (panel.shown.present() ? 1 : -1) / WARM_UP_TIME, 0, 1);
        }
    }

    public static void render(DomeRecord inside, ClientLevel level, RenderLevelStageEvent event, float partialTick, float power) {
        if (!inside.id().equals(dome) || PANELS.isEmpty() || power <= 0) {
            return;
        }
        int count = (int) PANELS.values().stream().filter(panel -> panel.wanted).count();
        PanelRow.Place place = places(inside, Math.max(1, count)).getFirst();
        HologramRenderer.render(inside, PANELS.values(), place, level, event, partialTick, power);
    }

    /** They hang opposite the main entrance, so whoever comes in looks at them. */
    private static List<PanelRow.Place> places(DomeRecord inside, int count) {
        return PanelRow.places(inside.shape(), Math.atan2(-inside.facing().getStepX(), -inside.facing().getStepZ()), count);
    }

    /** How many panels are completely open, for tests in the running game. */
    public static int open() {
        return (int) PANELS.values().stream().filter(panel -> panel.unfolded >= 1).count();
    }

    private HologramPanels() {}
}
