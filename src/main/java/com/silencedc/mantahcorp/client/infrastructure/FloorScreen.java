package com.silencedc.mantahcorp.client.infrastructure;

import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.network.ElevatorPayloads.ChooseFloor;
import com.silencedc.mantahcorp.network.ElevatorPayloads.Floor;
import com.silencedc.mantahcorp.network.ElevatorPayloads.OfferFloors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** The floor selection of an elevator, with the top floor at the top. */
public final class FloorScreen extends Screen {
    private static final int WIDTH = 150;
    private static final int ROW = 20;
    private static final int HEADER = 26;

    private final OfferFloors offer;
    private Rect panel;
    private int page;

    private FloorScreen(OfferFloors offer) {
        super(Component.literal(offer.name()));
        this.offer = offer;
    }

    public static void open(OfferFloors offer) {
        Minecraft.getInstance().setScreen(new FloorScreen(offer));
    }

    private int perPage() {
        return Math.max(1, (height - 60 - HEADER) / ROW);
    }

    @Override
    protected void init() {
        List<Floor> floors = offer.floors();
        int perPage = perPage();
        int pages = (floors.size() + perPage - 1) / perPage;
        page = Math.clamp(page, 0, pages - 1);
        int shown = Math.min(perPage, floors.size());
        int panelHeight = HEADER + shown * ROW + (pages > 1 ? ROW : 0) + 8;
        panel = new Rect((width - WIDTH) / 2, (height - panelHeight) / 2, WIDTH, panelHeight);
        for (int i = 0; i < shown && page * perPage + i < floors.size(); i++) {
            int number = floors.size() - page * perPage - i;
            Floor floor = floors.get(number - 1);
            Component label = floor.name().isEmpty() ? Component.translatable("screen.mantahcorp.floor", number) : Component.literal(floor.name());
            TabletButton button = new TabletButton(new Rect(panel.x() + 10, panel.y() + HEADER + i * ROW, WIDTH - 20, ROW - 3), label, () -> {
                PacketDistributor.sendToServer(new ChooseFloor(offer.elevator(), floor.y()));
                onClose();
            });
            button.selected = floor.y() == offer.here();
            addRenderableWidget(button);
        }
        if (pages > 1) {
            int y = panel.y() + HEADER + shown * ROW;
            int half = (WIDTH - 24) / 2;
            TabletButton up = new TabletButton(new Rect(panel.x() + 10, y, half, ROW - 3), Component.translatable("screen.mantahcorp.higher"), () -> turn(-1));
            TabletButton down = new TabletButton(new Rect(panel.x() + 14 + half, y, half, ROW - 3), Component.translatable("screen.mantahcorp.lower"), () -> turn(1));
            up.active = page > 0;
            down.active = page < pages - 1;
            addRenderableWidget(up);
            addRenderableWidget(down);
        }
    }

    private void turn(int by) {
        page += by;
        rebuildWidgets();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, panel);
        TabletStyle.text(graphics, font, title, panel.x() + 10, panel.y() + 10, WIDTH - 20, TabletStyle.TEXT_BRIGHT);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
