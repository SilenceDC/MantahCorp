package com.silencedc.mantahcorp.client.center;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Draws the parts every page is made of, and remembers which of them can be clicked. */
final class Painter {
    interface Act {
        /** @param add with the control key, to add to what is chosen */
        void run(boolean add);
    }

    private record Zone(Rect area, @Nullable Rect within, Act act) {}

    final GuiGraphics graphics;
    final Font font;
    final CenterView.Clip clip;
    final double mouseX;
    final double mouseY;
    /** False on a wall, where nothing can be pressed. */
    final boolean interactive;
    private final List<Zone> zones = new ArrayList<>();
    /** The list that is being drawn. What sticks out of it cannot be clicked. */
    @Nullable
    private Rect within;

    Painter(GuiGraphics graphics, Font font, CenterView.Clip clip, double mouseX, double mouseY, boolean interactive) {
        this.graphics = graphics;
        this.font = font;
        this.clip = clip;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.interactive = interactive;
    }

    void begin(Rect area) {
        clip.begin(area.x(), area.y(), area.right(), area.bottom());
        within = area;
    }

    void end() {
        clip.end();
        within = null;
    }

    void zone(Rect area, Act act) {
        if (interactive) {
            zones.add(new Zone(area, within, act));
        }
    }

    /** True if something was there. */
    boolean press(double x, double y, boolean add) {
        for (int i = zones.size() - 1; i >= 0; i--) {
            Zone zone = zones.get(i);
            if (zone.area.contains(x, y) && (zone.within == null || zone.within.contains(x, y))) {
                zone.act.run(add);
                return true;
            }
        }
        return false;
    }

    boolean hovers(Rect area) {
        return interactive && area.contains(mouseX, mouseY) && (within == null || within.contains(mouseX, mouseY));
    }

    void fill(Rect area, int color) {
        graphics.fill(area.x(), area.y(), area.right(), area.bottom(), color);
    }

    void frame(Rect area, int color) {
        graphics.fill(area.x(), area.y(), area.right(), area.y() + 1, color);
        graphics.fill(area.x(), area.bottom() - 1, area.right(), area.bottom(), color);
        graphics.fill(area.x(), area.y(), area.x() + 1, area.bottom(), color);
        graphics.fill(area.right() - 1, area.y(), area.right(), area.bottom(), color);
    }

    /** A box with a title. Returns the room inside. */
    Rect panel(Rect area, Component title) {
        fill(area, CenterStyle.PANEL);
        graphics.fill(area.x(), area.y(), area.right(), area.y() + 11, CenterStyle.BAR);
        graphics.fill(area.x(), area.y(), area.x() + 2, area.y() + 11, CenterStyle.AMBER);
        text(title, area.x() + 6, area.y() + 2, area.width() - 8, CenterStyle.TEXT);
        return new Rect(area.x() + 2, area.y() + 13, area.width() - 4, Math.max(0, area.height() - 15));
    }

    void text(Component text, int x, int y, int most, int color) {
        TabletStyle.text(graphics, font, text, x, y, most, color);
    }

    /** Ends at x. Returns where it begins. */
    int textRight(Component text, int x, int y, int most, int color) {
        int wide = Math.min(most, font.width(text));
        text(text, x - wide, y, wide, color);
        return x - wide;
    }

    void textMiddle(Component text, Rect area, int color) {
        int wide = Math.min(area.width() - 4, font.width(text));
        text(text, area.x() + (area.width() - wide) / 2, area.y() + (area.height() - 8) / 2, wide, color);
    }

    void button(Rect area, Component label, boolean active, boolean chosen, Act act) {
        button(area, label, active, chosen, false, act);
    }

    void button(Rect area, Component label, boolean active, boolean chosen, boolean alarm, Act act) {
        boolean lit = active && hovers(area);
        fill(area, alarm && active ? lit ? 0xFF8A2A27 : CenterStyle.RED_DARK : chosen ? 0xFF4A3A1B : lit ? CenterStyle.BUTTON_LIT : CenterStyle.BUTTON);
        graphics.fill(area.x(), area.bottom() - 1, area.right(), area.bottom(), chosen ? CenterStyle.AMBER : alarm && active ? CenterStyle.RED : CenterStyle.LINE);
        int color = !active ? 0xFF56636D : chosen ? CenterStyle.AMBER : lit ? CenterStyle.BRIGHT : CenterStyle.TEXT;
        int wide = Math.min(area.width() - 4, font.width(label));
        text(label, area.x() + (area.width() - wide) / 2, area.y() + (area.height() - 7) / 2, wide, color);
        if (active) {
            zone(area, act);
        }
    }

    /** From 0 to 1. */
    void meter(Rect area, double value, int color) {
        fill(area, CenterStyle.LINE);
        graphics.fill(area.x(), area.y(), area.x() + (int) Math.round(area.width() * Math.clamp(value, 0, 1)), area.bottom(), color);
    }

    /** A line of dots, because the interface only knows rectangles. */
    void dots(double x1, double y1, double x2, double y2, int apart, int color, Rect inside) {
        double length = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        if (!(length < 20000)) {
            return;
        }
        for (double at = 0; at <= length; at += apart) {
            int x = (int) Math.floor(x1 + (x2 - x1) * (length == 0 ? 0 : at / length));
            int y = (int) Math.floor(y1 + (y2 - y1) * (length == 0 ? 0 : at / length));
            if (inside.contains(x, y)) {
                graphics.fill(x, y, x + 1, y + 1, color);
            }
        }
    }
}
