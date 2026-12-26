package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.DrivePlan;
import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletScreen;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TabletPayloads.ViewSection;
import com.silencedc.mantahcorp.network.VehiclePayloads.ArrangeConvoy;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.vehicle.ConvoyRecord;
import com.silencedc.mantahcorp.vehicle.ConvoyView;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Cars and robots on the left, the convoy from the front to the back on the right. */
public final class ConvoyScreen extends Screen {
    private static final int CAR = 0xFF4FE3FF;
    private static final int ROBOT = 0xFFFFB820;

    @Nullable
    private final Screen parent;
    private ProfileLayout layout;
    @Nullable
    private ConvoyView view;
    private final ScrollList others = new ScrollList();
    private final ScrollList members = new ScrollList();
    @Nullable
    private UUID chosen;
    private TabletButton forward;
    private TabletButton back;
    private TabletButton out;
    private TabletButton drive;
    private TabletButton follow;
    private TabletButton stop;
    private boolean subscribed;

    ConvoyScreen(@Nullable Screen parent) {
        super(text("title"));
        this.parent = parent;
    }

    public boolean isLoaded() {
        return view != null;
    }

    @Override
    protected void init() {
        layout = ProfileLayout.compute(width, height, 2);
        addRenderableWidget(new TabletButton(layout.save(), text("done"), this::onClose));
        forward = addRenderableWidget(new TabletButton(layout.button(0, 0, 3), text("forward"), () -> move(-1)));
        back = addRenderableWidget(new TabletButton(layout.button(0, 1, 3), text("back"), () -> move(1)));
        out = addRenderableWidget(new TabletButton(layout.button(0, 2, 3), text("out"), () -> {
            List<UUID> order = order();
            order.remove(chosen);
            chosen = null;
            arrange(order);
        }));
        drive = addRenderableWidget(new TabletButton(layout.button(1, 0, 3), text("drive"), () -> {
            int cars = (int) view.members().stream().filter(ConvoyView.Entry::vehicle).count();
            TabletScreen tablet = parent instanceof TabletScreen screen ? screen : new TabletScreen(TabletSection.VEHICLES);
            minecraft.setScreen(tablet);
            tablet.chooseRoute(new DrivePlan(cars));
        }));
        follow = addRenderableWidget(new TabletButton(layout.button(1, 1, 3), text("follow"), () -> perform(TabletAction.CONVOY_FOLLOW)));
        stop = addRenderableWidget(new TabletButton(layout.button(1, 2, 3), text("stop"), () -> perform(TabletAction.CONVOY_STOP)));
        others.place(layout.left());
        members.place(layout.right());
        if (!subscribed) {
            subscribed = true;
            PacketDistributor.sendToServer(new ViewSection(Optional.of(TabletSection.VEHICLES), Optional.of(Util.NIL_UUID)));
        }
        refresh();
    }

    private static void perform(TabletAction action) {
        PacketDistributor.sendToServer(new Perform(action, Util.NIL_UUID));
    }

    void show(ConvoyView update) {
        view = update;
        refresh();
    }

    private List<UUID> order() {
        return new ArrayList<>(view.members().stream().map(ConvoyView.Entry::id).toList());
    }

    private void arrange(List<UUID> order) {
        PacketDistributor.sendToServer(new ArrangeConvoy(order));
    }

    /** Beside the car that has the fewest robots so far. */
    private int placeForRobot() {
        int best = view.members().size();
        int fewest = Integer.MAX_VALUE;
        int with = 0;
        for (int i = view.members().size() - 1; i >= 0; i--) {
            if (!view.members().get(i).vehicle()) {
                with++;
                continue;
            }
            if (with <= fewest) {
                fewest = with;
                best = i + 1 + with;
            }
            with = 0;
        }
        return best;
    }

    private void move(int by) {
        List<UUID> order = order();
        int from = order.indexOf(chosen);
        int to = from + by;
        if (from >= 0 && to >= 0 && to < order.size()) {
            order.remove(from);
            order.add(to, chosen);
            arrange(order);
        }
    }

    private void refresh() {
        if (stop == null) {
            return;
        }
        boolean free = view != null && !view.isUnderWay();
        int index = view == null ? -1 : order().indexOf(chosen);
        boolean car = view != null && view.members().stream().anyMatch(ConvoyView.Entry::vehicle);
        forward.active = free && index > 0;
        back.active = free && index >= 0 && index < view.members().size() - 1;
        out.active = free && index >= 0;
        drive.active = car;
        follow.active = car && free;
        stop.active = view != null && view.isUnderWay();
        if (view == null) {
            return;
        }
        List<ScrollList.Line> lines = new ArrayList<>();
        for (ConvoyView.Entry entry : view.others()) {
            lines.add(new ScrollList.Line(Component.literal(entry.name()), text("away", entry.away()), entry.vehicle() ? CAR : ROBOT, false));
        }
        others.show(lines);
        lines = new ArrayList<>();
        int cars = 0;
        for (ConvoyView.Entry entry : view.members()) {
            cars += entry.vehicle() ? 1 : 0;
            String place = !entry.vehicle() ? "beside" : cars == 1 ? "leads" : "place";
            lines.add(new ScrollList.Line(Component.literal(entry.name()), text(place, Math.max(1, cars)), entry.vehicle() ? CAR : ROBOT, entry.id().equals(chosen)));
        }
        members.show(lines);
    }

    // --- Drawing ---

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());
        Rect header = layout.header();
        TabletStyle.text(graphics, font, title, header.x(), header.y() + 2, header.width() / 2, TabletStyle.TEXT_BRIGHT);
        if (view == null) {
            TabletStyle.text(graphics, font, Component.translatable("tablet.mantahcorp.connecting"), header.x() + header.width() / 2, header.y() + 2, header.width() / 2, TabletStyle.TEXT_MUTED);
            return;
        }
        Component state = Component.translatable("tablet.mantahcorp.convoy.state_" + view.state());
        int wide = Math.min(font.width(state), header.width() / 2 - 6);
        TabletStyle.text(graphics, font, state, header.right() - wide, header.y() + 2, wide, TabletStyle.EDGE);
        others.render(graphics, font, text("others"), text("no_others"), mouseX, mouseY);
        members.render(graphics, font, text("members"), text("nobody"), mouseX, mouseY);
    }

    // --- Mouse ---

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && view != null) {
            int index = members.at(x, y);
            if (index >= 0) {
                chosen = view.members().get(index).id();
                refresh();
                return true;
            }
            index = others.at(x, y);
            if (index >= 0 && !view.isUnderWay() && view.members().size() < ConvoyRecord.MOST) {
                List<UUID> order = order();
                chosen = view.others().get(index).id();
                order.add(view.others().get(index).vehicle() ? order.size() : placeForRobot(), chosen);
                arrange(order);
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return others.scrolled(x, y, scrollY) || members.scrolled(x, y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public void removed() {
        subscribed = false;
        PacketDistributor.sendToServer(new ViewSection(Optional.empty()));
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
        return Component.translatable("tablet.mantahcorp.convoy." + key, args);
    }
}
