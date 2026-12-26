package com.silencedc.mantahcorp.client.dome;

import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletSlider;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.dome.DomeEntrances;
import com.silencedc.mantahcorp.dome.DomeShape;
import com.silencedc.mantahcorp.network.DomePayloads.BuildDome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

/** Plans a dome. The panel stays on the left, so its outline can be seen in the world beside it. */
public final class PlannerScreen extends Screen {
    private static final int WIDTH = 150;
    private static final int ROW = 20;
    private static final int ROWS = 9;
    private static final int HEADER = 24;

    /** Remembered between uses, like the outline, so one can close it to have a look around. */
    private static int radius = 24;
    private static int domeHeight = 16;
    private static DomeEntrances entrances = DomeEntrances.BOTH;
    private static boolean dig;
    private static boolean supports;
    private static boolean net;

    private final BlockPos center;
    private Direction facing;
    private String name;
    private Rect panel;
    private TabletButton build;

    PlannerScreen(BlockPos center, String name, Direction facing) {
        super(Component.translatable("tablet.mantahcorp.dome.plan"));
        this.center = center;
        this.name = name;
        this.facing = facing;
    }

    @Override
    protected void init() {
        int tall = HEADER + ROWS * ROW + 20;
        panel = new Rect(12, Math.max(6, (height - tall) / 2), WIDTH, tall);
        EditBox box = new EditBox(font, panel.x() + 13, panel.y() + HEADER + 4, WIDTH - 26, 12, ClimateScreen.text("name"));
        box.setBordered(false);
        box.setMaxLength(32);
        box.setValue(name);
        box.setResponder(text -> {
            name = text;
            refresh();
        });
        addRenderableWidget(box);
        int widest = dig ? DomeShape.MAX_DUG_RADIUS : DomeShape.MAX_RADIUS;
        int highest = dig ? DomeShape.MAX_DUG_RADIUS : DomeShape.MAX_HEIGHT;
        radius = Math.min(radius, widest);
        domeHeight = Math.min(domeHeight, highest);
        addRenderableWidget(new TabletSlider(row(1), DomeShape.MIN_RADIUS, widest, radius, value -> ClimateScreen.text("radius", value), value -> {
            radius = value;
            refresh();
        }, () -> { }));
        addRenderableWidget(new TabletSlider(row(2), DomeShape.MIN_HEIGHT, highest, domeHeight, value -> ClimateScreen.text("height", value), value -> {
            domeHeight = value;
            refresh();
        }, () -> { }));
        addRenderableWidget(new TabletButton(row(3), ClimateScreen.text("entrances_" + entrances.name().toLowerCase(Locale.ROOT)), () -> {
            entrances = DomeEntrances.values()[(entrances.ordinal() + 1) % DomeEntrances.values().length];
            rebuildWidgets();
        }));
        addRenderableWidget(new TabletButton(row(4), ClimateScreen.text("facing", ClimateScreen.text("direction_" + facing.getSerializedName())), () -> {
            facing = facing.getClockWise();
            rebuildWidgets();
        }));
        TabletButton ground = new TabletButton(row(5), ClimateScreen.text(dig ? "dig_on" : "dig_off"), () -> {
            dig = !dig;
            rebuildWidgets();
        });
        ground.selected = dig;
        ground.active = !net;
        addRenderableWidget(ground);
        TabletButton bars = new TabletButton(row(6), ClimateScreen.text(net ? "roof_net" : supports ? "roof_bars" : "roof_glass"), () -> {
            // Glass, glass with bars, net, and from the beginning.
            boolean next = supports && !net;
            supports = !supports && !net;
            net = next;
            dig &= !net;
            rebuildWidgets();
        });
        bars.selected = supports || net;
        addRenderableWidget(bars);
        build = addRenderableWidget(new TabletButton(row(7), ClimateScreen.text("build"), () -> {
            PacketDistributor.sendToServer(new BuildDome(center, name, radius, domeHeight, facing, entrances, dig, supports, net));
            DomePreview.clear();
            onClose();
        }));
        build.selected = true;
        int half = (WIDTH - 23) / 2;
        Rect last = row(8);
        addRenderableWidget(new TabletButton(new Rect(last.x(), last.y(), half, last.height()), ClimateScreen.text("look"), this::onClose));
        addRenderableWidget(new TabletButton(new Rect(last.right() - half, last.y(), half, last.height()), ClimateScreen.text("cancel"), () -> {
            DomePreview.clear();
            onClose();
        }));
        refresh();
    }

    private Rect row(int index) {
        return new Rect(panel.x() + 10, panel.y() + HEADER + index * ROW, WIDTH - 20, ROW - 3);
    }

    private boolean fits() {
        return new DomeShape(radius, domeHeight).fits(entrances);
    }

    private void refresh() {
        if (build != null) {
            build.active = fits() && !name.isBlank();
        }
        DomePreview.show(minecraft.level, center, name, new DomeShape(radius, domeHeight), facing, entrances, fits());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, panel);
        TabletStyle.text(graphics, font, title, panel.x() + 10, panel.y() + 9, WIDTH - 20, TabletStyle.TEXT_BRIGHT);
        TabletStyle.box(graphics, row(0));
        Component hint = fits() ? ClimateScreen.text("size", radius * 2 + 1) : ClimateScreen.text("too_small");
        TabletStyle.text(graphics, font, hint, panel.x() + 10, panel.bottom() - 15, WIDTH - 20, fits() ? TabletStyle.TEXT_MUTED : TabletStyle.WARNING);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
