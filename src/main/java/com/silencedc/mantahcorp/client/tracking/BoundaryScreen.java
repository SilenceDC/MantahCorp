package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletSlider;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.network.TrackingPayloads.CreateArea;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** The last step of making an area: its name and height. The border is visible in the world beside the panel. */
public final class BoundaryScreen extends Screen {
    private static final int WIDTH = 150;
    private static final int ROW = 20;
    private static final int HEADER = 24;
    /** Remembered between uses. */
    private static int above = 16;
    private static int below = 4;

    private final BlockPos from;
    private final BlockPos to;
    private String name;
    private Rect panel;
    private TabletButton create;

    BoundaryScreen(BlockPos from, BlockPos to, String name) {
        super(ProfileScreen.text("new_area"));
        this.from = BlockPos.min(from, to);
        this.to = BlockPos.max(from, to);
        this.name = name;
    }

    @Override
    protected void init() {
        int tall = HEADER + 4 * ROW + 20;
        panel = new Rect(12, Math.max(6, (height - tall) / 2), WIDTH, tall);
        Rect first = row(0);
        addRenderableWidget(ProfileScreen.nameBox(first, name, text -> {
            name = text;
            refresh();
        }));
        addRenderableWidget(new TabletSlider(row(1), 3, 128, above, value -> ProfileScreen.text("above", value), value -> {
            above = value;
            refresh();
        }, () -> { }));
        addRenderableWidget(new TabletSlider(row(2), 0, 64, below, value -> ProfileScreen.text("below", value), value -> {
            below = value;
            refresh();
        }, () -> { }));
        Rect last = row(3);
        int half = (last.width() - 4) / 2;
        create = addRenderableWidget(new TabletButton(new Rect(last.x(), last.y(), half, last.height()), ProfileScreen.text("create"), () -> {
            PacketDistributor.sendToServer(new CreateArea(low(), high(), name));
            onClose();
        }));
        create.selected = true;
        addRenderableWidget(new TabletButton(new Rect(last.right() - half, last.y(), half, last.height()), ProfileScreen.text("cancel"), this::onClose));
        refresh();
    }

    private Rect row(int index) {
        return new Rect(panel.x() + 10, panel.y() + HEADER + index * ROW, WIDTH - 20, ROW - 3);
    }

    private BlockPos low() {
        return from.below(below);
    }

    private BlockPos high() {
        return to.above(above);
    }

    private void refresh() {
        if (create != null) {
            create.active = !name.isBlank();
        }
        BoundaryView.plan(low(), high());
    }

    @Override
    public void removed() {
        BoundaryView.plan(null, null);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, panel);
        TabletStyle.text(graphics, font, title, panel.x() + 10, panel.y() + 9, WIDTH - 20, TabletStyle.TEXT_BRIGHT);
        TabletStyle.box(graphics, row(0));
        Component size = Component.translatable("tablet.mantahcorp.area.size", to.getX() - from.getX() + 1, to.getZ() - from.getZ() + 1, high().getY() - low().getY() + 1);
        TabletStyle.text(graphics, font, size, panel.x() + 10, panel.bottom() - 15, WIDTH - 20, TabletStyle.TEXT_MUTED);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
