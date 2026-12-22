package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/** A short list with a heading on a tablet screen. */
final class ScrollList {
    static final int LINE = 13;
    private static final int HEADING = 12;

    /** @param color of the text on the right and of the mark at the edge */
    record Line(Component left, Component right, int color, boolean lit) {}

    private Rect area = new Rect(0, 0, 0, 0);
    private List<Line> lines = List.of();
    private double scroll;

    void place(Rect area) {
        this.area = area;
        scroll = Mth.clamp(scroll, 0, most());
    }

    void show(List<Line> lines) {
        this.lines = lines;
        scroll = Mth.clamp(scroll, 0, most());
    }

    private Rect rows() {
        return new Rect(area.x(), area.y() + HEADING, area.width(), area.height() - HEADING);
    }

    private int most() {
        return Math.max(0, lines.size() * LINE - 1 - rows().height());
    }

    void render(GuiGraphics graphics, Font font, Component heading, Component empty, int mouseX, int mouseY) {
        TabletStyle.text(graphics, font, heading, area.x() + 1, area.y() + 1, area.width() - 2, TabletStyle.EDGE);
        Rect rows = rows();
        graphics.fill(rows.x(), rows.y() - 1, rows.right(), rows.y(), TabletStyle.EDGE_DIM);
        if (lines.isEmpty()) {
            TabletStyle.text(graphics, font, empty, rows.x() + 3, rows.y() + 5, rows.width() - 6, TabletStyle.TEXT_MUTED);
            return;
        }
        int wide = rows.width() - (most() > 0 ? 5 : 0);
        int hovered = at(mouseX, mouseY);
        graphics.enableScissor(rows.x(), rows.y(), rows.right(), rows.bottom());
        for (int i = (int) (scroll / LINE); i < lines.size() && i * LINE - scroll < rows.height(); i++) {
            Line line = lines.get(i);
            int y = rows.y() + i * LINE - (int) scroll;
            graphics.fill(rows.x(), y, rows.x() + wide, y + LINE - 1, line.lit || i == hovered ? TabletStyle.PANEL_LIT : TabletStyle.PANEL);
            graphics.fill(rows.x(), y, rows.x() + 2, y + LINE - 1, line.color);
            int rightWide = Math.min(font.width(line.right), wide / 2);
            TabletStyle.text(graphics, font, line.left, rows.x() + 5, y + 2, wide - rightWide - 12, TabletStyle.TEXT_BRIGHT);
            TabletStyle.text(graphics, font, line.right, rows.x() + wide - rightWide - 3, y + 2, rightWide, line.color);
        }
        graphics.disableScissor();
        if (most() > 0) {
            int track = rows.height();
            int thumb = Math.max(8, track * track / (track + most()));
            int top = rows.y() + (int) ((track - thumb) * scroll / most());
            graphics.fill(rows.right() - 3, top, rows.right(), top + thumb, TabletStyle.EDGE);
        }
    }

    /** The line under the mouse, or -1. */
    int at(double x, double y) {
        if (!rows().contains(x, y)) {
            return -1;
        }
        int index = (int) ((y - rows().y() + scroll) / LINE);
        return index < lines.size() ? index : -1;
    }

    boolean scrolled(double x, double y, double by) {
        if (!area.contains(x, y)) {
            return false;
        }
        scroll = Mth.clamp(scroll - by * LINE, 0, most());
        return true;
    }
}
