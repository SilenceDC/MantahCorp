package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletSlider;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.network.TrackingPayloads.ChangeCollar;
import com.silencedc.mantahcorp.network.TrackingPayloads.ChangeCollar.Change;
import com.silencedc.mantahcorp.network.TrackingPayloads.ShowCollar;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** How far a dinosaur with a shock collar may go, and from where. */
public final class CollarScreen extends Screen {
    private static final int WIDTH = 200;
    private static final int ROW = 20;
    private static final int ROWS = 5;
    private static final int HEADER = 48;
    private static final int STEP = 8;

    @Nullable
    private final Screen parent;
    private ShowCollar shown;
    private Rect panel;
    private int radius;

    CollarScreen(@Nullable Screen parent, ShowCollar shown) {
        super(text("title", shown.name()));
        this.parent = parent;
        this.shown = shown;
        this.radius = shown.collar().radius();
    }

    boolean isAbout(ShowCollar other) {
        return other.collar().dinosaur().equals(shown.collar().dinosaur());
    }

    void show(ShowCollar update) {
        shown = update;
        if (!isDragging()) {
            radius = update.collar().radius();
            rebuildWidgets();
        }
    }

    @Override
    protected void init() {
        int tall = HEADER + ROWS * ROW + 8;
        panel = new Rect((width - WIDTH) / 2, Math.max(4, (height - tall) / 2), WIDTH, tall);
        addRenderableWidget(new TabletSlider(row(0, 0, 1), CollarRecord.LEAST / STEP, CollarRecord.MOST / STEP, radius / STEP, value -> text("radius", value * STEP),
                value -> radius = value * STEP, () -> send(Change.SETTINGS, shown.collar().on())));
        TabletButton power = new TabletButton(row(1, 0, 1), text(shown.collar().on() ? "on" : "off"), () -> send(Change.SETTINGS, !shown.collar().on()));
        power.selected = shown.collar().on();
        addRenderableWidget(power);
        addRenderableWidget(new TabletButton(row(2, 0, 2), text("home_here"), () -> send(Change.HOME_HERE, shown.collar().on())));
        addRenderableWidget(new TabletButton(row(2, 1, 2), text("home_area"), () -> send(Change.HOME_AREA, shown.collar().on())));
        TabletButton call = new TabletButton(row(3, 0, 1), text("call"), () -> send(Change.CALL, shown.collar().on()));
        call.active = shown.collar().on() && !shown.returning();
        addRenderableWidget(call);
        addRenderableWidget(new TabletButton(row(4, 0, 1), text("done"), this::onClose));
    }

    private Rect row(int index, int column, int columns) {
        int wide = (WIDTH - 20 - (columns - 1) * 4) / columns;
        return new Rect(panel.x() + 10 + column * (wide + 4), panel.y() + HEADER + index * ROW, wide, ROW - 3);
    }

    private void send(Change change, boolean on) {
        PacketDistributor.sendToServer(new ChangeCollar(shown.collar().dinosaur(), change, radius, on));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, panel);
        int x = panel.x() + 10;
        TabletStyle.text(graphics, font, title, x, panel.y() + 9, WIDTH - 20, TabletStyle.TEXT_BRIGHT);
        CollarRecord collar = shown.collar();
        TabletStyle.text(graphics, font, text("home", (int) Math.floor(collar.home().x()), (int) Math.floor(collar.home().z()), shown.away()), x, panel.y() + 22, WIDTH - 20, TabletStyle.TEXT_MUTED);
        String state = !collar.on() ? "state_off" : shown.returning() ? "state_returning" : collar.hurting() ? "state_hurting" : "state_ready";
        TabletStyle.text(graphics, font, text(state), x, panel.y() + 34, WIDTH - 20, shown.returning() ? TabletStyle.WARNING : TabletStyle.TEXT);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("tablet.mantahcorp.collar." + key, args);
    }
}
