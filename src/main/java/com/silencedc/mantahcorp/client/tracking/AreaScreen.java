package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.tablet.TabletButton;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tablet.TabletStyle;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TabletPayloads.ViewSection;
import com.silencedc.mantahcorp.network.TrackingPayloads.LinkDoor;
import com.silencedc.mantahcorp.network.TrackingPayloads.Rename;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tracking.AreaProfile;
import com.silencedc.mantahcorp.tracking.Boundary;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** One containment area: its name, who lives there, which doors belong to it, and its lockdown. */
public final class AreaScreen extends Screen {
    private final UUID area;
    @Nullable
    private final Screen parent;
    private ProfileLayout layout;
    @Nullable
    private AreaProfile profile;
    private final ScrollList residents = new ScrollList();
    private final ScrollList doors = new ScrollList();
    private EditBox name;
    private String typed = "";
    private TabletButton save;
    private TabletButton response;
    private TabletButton seal;
    private TabletButton purpose;
    private TabletButton remove;
    private TabletButton less;
    private TabletButton more;
    private boolean sureToRemove;
    private boolean subscribed;

    AreaScreen(UUID area, @Nullable Screen parent) {
        super(text("title"));
        this.area = area;
        this.parent = parent;
    }

    public boolean isLoaded() {
        return profile != null;
    }

    @Override
    protected void init() {
        layout = ProfileLayout.compute(width, height, 2);
        name = ProfileScreen.nameBox(layout.name(), typed, text -> {
            typed = text;
            refresh();
        });
        addRenderableWidget(name);
        save = addRenderableWidget(new TabletButton(layout.save(), ProfileScreen.text("rename"), () -> PacketDistributor.sendToServer(new Rename(true, area, typed))));
        response = addRenderableWidget(new TabletButton(layout.button(0, 0, 3), Component.empty(), () -> send(TabletAction.AREA_RESPONSE)));
        seal = addRenderableWidget(new TabletButton(layout.button(0, 1, 3), Component.empty(), () -> send(TabletAction.AREA_SEAL)));
        seal.alarm = true;
        purpose = addRenderableWidget(new TabletButton(layout.button(0, 2, 3), Component.empty(), () -> send(TabletAction.AREA_PURPOSE)));
        remove = addRenderableWidget(new TabletButton(layout.button(1, 0, 4), Component.empty(), () -> {
            if (sureToRemove) {
                send(TabletAction.AREA_REMOVE);
            } else {
                sureToRemove = true;
                refresh();
            }
        }));
        remove.alarm = true;
        addRenderableWidget(new TabletButton(layout.button(1, 3, 4), ProfileScreen.text("done"), this::onClose));
        less = addRenderableWidget(new TabletButton(layout.button(1, 1, 4), text("patrol_less"), () -> send(TabletAction.AREA_PATROL_LESS)));
        more = addRenderableWidget(new TabletButton(layout.button(1, 2, 4), Component.empty(), () -> send(TabletAction.AREA_PATROL_MORE)));
        residents.place(layout.left());
        doors.place(layout.right());
        if (!subscribed) {
            subscribed = true;
            PacketDistributor.sendToServer(new ViewSection(Optional.of(TabletSection.PADDOCKS), Optional.of(area)));
        }
        refresh();
    }

    private void send(TabletAction action) {
        PacketDistributor.sendToServer(new Perform(action, area));
    }

    void show(Optional<AreaProfile> update) {
        if (update.isEmpty()) {
            onClose(); // It was removed, perhaps by the button here.
            return;
        }
        if (!update.get().id().equals(area)) {
            return;
        }
        boolean untouched = profile == null || typed.equals(profile.boundary().name());
        profile = update.get();
        if (untouched && !typed.equals(profile.boundary().name())) {
            typed = profile.boundary().name();
            name.setValue(typed);
        }
        residents.show(profile.residents().stream().map(resident -> new ScrollList.Line(Component.literal(resident.name()),
                Component.translatable("tablet.mantahcorp.status." + resident.status()), TabletStyle.color(resident.tone()), false)).toList());
        doors.show(profile.doors().stream().map(door -> new ScrollList.Line(Component.literal(door.name()),
                door.linked() ? text("linked") : text("distance", door.distance()), door.linked() ? TabletStyle.EDGE : TabletStyle.TEXT_MUTED, door.linked())).toList());
        refresh();
    }

    private void refresh() {
        if (more == null) {
            return;
        }
        AccessLevel access = profile == null ? AccessLevel.NONE : profile.access();
        save.active = access.allows(AccessLevel.ADMIN) && !typed.isBlank() && !typed.equals(profile.boundary().name());
        response.active = access.allows(TabletAction.AREA_RESPONSE.required());
        response.setMessage(text("response_"
                + (profile == null ? "facility" : profile.response().name().toLowerCase(Locale.ROOT))));
        purpose.active = access.allows(TabletAction.AREA_PURPOSE.required());
        purpose.setMessage(text("purpose_" + (profile == null ? "paddock" : profile.purpose().name().toLowerCase(Locale.ROOT))));
        boolean sealed = profile != null && profile.sealed();
        seal.active = access.allows(sealed ? AccessLevel.SECURITY : AccessLevel.STAFF);
        seal.selected = sealed;
        seal.setMessage(text(sealed ? "unseal" : "seal"));
        int patrols = profile == null ? 0 : profile.patrols();
        less.active = access.allows(TabletAction.AREA_PATROL_LESS.required()) && patrols > 0;
        more.active = access.allows(TabletAction.AREA_PATROL_MORE.required());
        more.setMessage(text("patrol_more", patrols));
        boolean dome = profile != null && profile.boundary().round();
        remove.active = access.allows(TabletAction.AREA_REMOVE.required()) && !dome;
        remove.setMessage(text(dome ? "belongs_to_dome" : sureToRemove ? "remove_sure" : "remove"));
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());
        Rect header = layout.header();
        TabletStyle.box(graphics, layout.name());
        if (profile == null) {
            TabletStyle.text(graphics, font, Component.translatable("tablet.mantahcorp.connecting"), header.x(), header.y() + 2, header.width(), TabletStyle.TEXT_MUTED);
            return;
        }
        Boundary b = profile.boundary();
        Component size = text("size", b.maxX() - b.minX() + 1, b.maxZ() - b.minZ() + 1, b.maxY() - b.minY() + 1);
        TabletStyle.text(graphics, font, text("title"), header.x(), header.y() + 2, header.width() / 2, TabletStyle.TEXT_BRIGHT);
        int wide = Math.min(font.width(size), header.width() / 2 - 6);
        TabletStyle.text(graphics, font, size, header.right() - wide, header.y() + 2, wide, TabletStyle.EDGE);
        residents.render(graphics, font, text("residents", profile.residents().size()), text("nobody"), mouseX, mouseY);
        doors.render(graphics, font, text("doors"), text("no_doors"), mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && profile != null) {
            int resident = residents.at(x, y);
            if (resident >= 0) {
                minecraft.setScreen(new ProfileScreen(profile.residents().get(resident).id(), this));
                return true;
            }
            int door = doors.at(x, y);
            if (door >= 0 && profile.access().allows(AccessLevel.SECURITY)) {
                AreaProfile.DoorChoice choice = profile.doors().get(door);
                PacketDistributor.sendToServer(new LinkDoor(area, choice.id(), !choice.linked()));
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return residents.scrolled(x, y, scrollY) || doors.scrolled(x, y, scrollY) || super.mouseScrolled(x, y, scrollX, scrollY);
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
        return Component.translatable("tablet.mantahcorp.area." + key, args);
    }
}
