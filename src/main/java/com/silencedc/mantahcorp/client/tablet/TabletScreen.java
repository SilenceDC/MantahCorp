package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.dome.DomeScreens;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TabletPayloads.ViewSection;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletRow;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tablet.TabletView;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The command tablet. It shows what the server last sent and asks for nothing between updates;
 * changing page and closing are the only messages besides button presses.
 */
public final class TabletScreen extends Screen {
    private final List<TabletButton> navigation = new ArrayList<>();
    private TabletLayout layout;
    private TabletSection section = TabletSection.DASHBOARD;
    private TabletView view;
    private List<TabletRow> visibleRows = List.of();
    private EditBox search;
    private String query = "";
    /** Rows that buttons act on. Several only through "Select all". */
    private final Set<UUID> selected = new LinkedHashSet<>();
    private double scroll;
    private boolean subscribed;
    /** The current page's buttons and the action each performs. */
    private final Map<TabletButton, TabletAction> actionButtons = new LinkedHashMap<>();
    private TabletButton responseMode;
    private TabletButton selectAll;
    private TabletButton emergency;
    private TabletButton lockdown;

    public TabletScreen() {
        super(Component.translatable("item.mantahcorp.command_tablet"));
    }

    @Override
    protected void init() {
        layout = TabletLayout.compute(width, height, footerRows());
        actionButtons.clear();
        responseMode = null;
        selectAll = null;
        emergency = null;
        lockdown = null;
        navigation.clear();
        for (TabletSection target : TabletSection.values()) {
            navigation.add(addRenderableWidget(new TabletButton(layout.navRow(target.ordinal()),
                    Component.translatable(target.translationKey()), () -> open(target))));
        }

        Rect s = layout.search();
        search = new EditBox(font, s.x() + 4, s.y() + 3, s.width() - 8, s.height() - 4,
                Component.translatable("tablet.mantahcorp.search"));
        search.setBordered(false);
        search.setMaxLength(64);
        search.setHint(Component.translatable("tablet.mantahcorp.search").withColor(TabletStyle.TEXT_MUTED));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            scroll = 0;
            filterRows();
            refreshControls();
        });
        addRenderableWidget(search);

        addFooter();

        if (!subscribed) {
            subscribed = true;
            PacketDistributor.sendToServer(new ViewSection(Optional.of(section)));
        }
        refreshControls();
    }

    private int footerRows() {
        return switch (section) {
            case CONTROL -> 3;
            case UNITS, INFRASTRUCTURE, DOMES -> 2;
            default -> 1;
        };
    }

    private void addFooter() {
        switch (section) {
            case DASHBOARD -> responseMode = addRenderableWidget(new TabletButton(layout.footer(), Component.empty(),
                    () -> send(TabletAction.TOGGLE_AUTOMATIC_RESPONSE, Util.NIL_UUID)));
            case ALERTS -> {
                addAction(0, 0, 2, TabletAction.AUTHORIZE_RESPONSE);
                addAction(1, 0, 2, TabletAction.STAND_DOWN);
            }
            case PADDOCKS -> addAction(0, 0, 1, TabletAction.AREA_RESPONSE);
            case CONTROL -> {
                addSelectAll();
                addAction(1, 0, 3, TabletAction.CONTROL_FOLLOW);
                addAction(2, 0, 3, TabletAction.CONTROL_STAY);
                addAction(0, 1, 3, TabletAction.CONTROL_HOME);
                addAction(1, 1, 3, TabletAction.CONTROL_SLEEP);
                addAction(2, 1, 3, TabletAction.CONTROL_RELEASE);
                addAction(0, 2, 2, TabletAction.CONTROL_POWER);
                emergency = addRenderableWidget(new TabletButton(layout.footerCell(1, 2, 2),
                        Component.translatable("tablet.mantahcorp.action.control_emergency"),
                        () -> send(TabletAction.CONTROL_EMERGENCY, Util.NIL_UUID)));
                emergency.alarm = true;
            }
            case INFRASTRUCTURE -> {
                addAction(0, 0, 3, TabletAction.DOOR_OPEN);
                addAction(1, 0, 3, TabletAction.DOOR_LOCK);
                addAction(2, 0, 3, TabletAction.DOOR_ACCESS);
                lockdown = addRenderableWidget(new TabletButton(layout.footerCell(0, 1, 1), Component.empty(),
                        () -> send(TabletAction.LOCKDOWN, Util.NIL_UUID)));
                lockdown.alarm = true;
            }
            case DOMES -> {
                addAction(0, 0, 4, TabletAction.DOME_TROPICAL);
                addAction(1, 0, 4, TabletAction.DOME_RAINFOREST);
                addAction(2, 0, 4, TabletAction.DOME_DESERT);
                addAction(3, 0, 4, TabletAction.DOME_ARCTIC);
                addAction(0, 1, 3, TabletAction.DOME_WEATHER);
                addAction(1, 1, 3, TabletAction.DOME_SKY);
                addAction(2, 1, 3, TabletAction.DOME_PANEL);
            }
            case UNITS -> {
                addSelectAll();
                addAction(1, 0, 3, TabletAction.ORDER_FOLLOW);
                addAction(2, 0, 3, TabletAction.ORDER_STAY);
                addAction(0, 1, 3, TabletAction.ORDER_PATROL);
                addAction(1, 1, 3, TabletAction.ORDER_CHARGE);
                addAction(2, 1, 3, TabletAction.ORDER_STANDBY);
            }
            default -> { }
        }
    }

    private void addSelectAll() {
        selectAll = addRenderableWidget(new TabletButton(layout.footerCell(0, 0, 3),
                Component.translatable("tablet.mantahcorp.select_all"), this::toggleSelectAll));
    }

    private void addAction(int column, int row, int columns, TabletAction action) {
        Component label = Component.translatable("tablet.mantahcorp.action." + action.name().toLowerCase(Locale.ROOT));
        actionButtons.put(addRenderableWidget(new TabletButton(layout.footerCell(column, row, columns), label,
                () -> {
                    if (action == TabletAction.DOME_PANEL) {
                        selected.stream().findFirst().ifPresent(DomeScreens::climate);
                    } else {
                        selected.forEach(target -> send(action, target));
                    }
                })), action);
    }

    /** Applies to the rows that match the search, so a group can be picked by typing. */
    private void toggleSelectAll() {
        boolean clear = allSelected();
        selected.clear();
        if (!clear) {
            visibleRows.forEach(row -> row.id().ifPresent(selected::add));
        }
        refreshControls();
    }

    private boolean allSelected() {
        return !selected.isEmpty() && visibleRows.stream().allMatch(row -> row.id().map(selected::contains).orElse(true));
    }

    @Override
    public void removed() {
        PacketDistributor.sendToServer(new ViewSection(Optional.empty()));
    }

    public void open(TabletSection target) {
        if (target == section) {
            return;
        }
        section = target;
        view = null;
        visibleRows = List.of();
        selected.clear();
        scroll = 0;
        query = "";
        PacketDistributor.sendToServer(new ViewSection(Optional.of(section)));
        rebuildWidgets(); // Each page has its own buttons.
    }

    /** Accepts an update from the server. A late answer for a page that was left is ignored. */
    void show(TabletView update) {
        if (update.section() == section) {
            view = update;
            filterRows();
            refreshControls();
        }
    }

    /** True once the current page has its data. */
    public boolean isLoaded() {
        return view != null;
    }

    public TabletSection section() {
        return section;
    }

    private static void send(TabletAction action, UUID target) {
        PacketDistributor.sendToServer(new Perform(action, target));
    }

    private void filterRows() {
        if (view == null) {
            visibleRows = List.of();
        } else if (query.isBlank()) {
            visibleRows = view.rows();
        } else {
            String wanted = query.toLowerCase(Locale.ROOT).trim();
            visibleRows = view.rows().stream().filter(row -> matches(row, wanted)).toList();
        }
        // Never act on something that is no longer on screen.
        selected.removeIf(id -> visibleRows.stream().noneMatch(row -> row.id().filter(id::equals).isPresent()));
        scroll = Mth.clamp(scroll, 0, maxScroll());
    }

    private static boolean matches(TabletRow row, String wanted) {
        return (row.title().getString() + " " + row.detail().getString() + " " + row.status().getString())
                .toLowerCase(Locale.ROOT).contains(wanted);
    }

    private void refreshControls() {
        for (int i = 0; i < navigation.size(); i++) {
            navigation.get(i).selected = i == section.ordinal();
        }
        boolean dashboard = section == TabletSection.DASHBOARD;
        search.visible = !dashboard;
        search.active = !dashboard;
        actionButtons.forEach((button, action) -> button.active = !selected.isEmpty() && permits(action));
        if (selectAll != null) {
            selectAll.active = visibleRows.stream().anyMatch(row -> row.id().isPresent());
            selectAll.selected = allSelected();
        }
        if (emergency != null) {
            emergency.active = permits(TabletAction.CONTROL_EMERGENCY) && view != null && !view.rows().isEmpty();
        }
        if (lockdown != null) {
            boolean on = view != null && view.lockdown();
            lockdown.active = view != null && view.access().allows(on ? AccessLevel.SECURITY : AccessLevel.STAFF);
            lockdown.selected = on;
            lockdown.setMessage(Component.translatable("tablet.mantahcorp.lockdown." + (on ? "end" : "start")));
        }
        if (responseMode != null) {
            responseMode.active = permits(TabletAction.TOGGLE_AUTOMATIC_RESPONSE);
            String mode = view != null && !view.automaticResponse() ? "manual" : "automatic";
            responseMode.setMessage(Component.translatable("tablet.mantahcorp.response." + mode));
        }
    }

    private boolean permits(TabletAction action) {
        return view != null && view.access().allows(action.required());
    }

    // --- Drawing ---

    /** Replaces the vanilla background, so the world behind the tablet is never blurred. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        TabletStyle.tablet(graphics, layout.panel());

        Rect header = layout.header();
        TabletStyle.text(graphics, font, title, header.x(), header.y() + 3, header.width() / 2, TabletStyle.TEXT_BRIGHT);
        Component access = view == null ? Component.translatable("tablet.mantahcorp.connecting")
                : Component.translatable("tablet.mantahcorp.access." + view.access().name().toLowerCase(Locale.ROOT));
        int accessWidth = Math.min(font.width(access), header.width() / 2 - 4);
        TabletStyle.text(graphics, font, access, header.right() - accessWidth, header.y() + 3, accessWidth, TabletStyle.EDGE);
        graphics.fill(header.x(), header.bottom() + 1, header.right(), header.bottom() + 2, TabletStyle.EDGE_DIM);

        if (section == TabletSection.DASHBOARD) {
            drawStatistics(graphics);
        } else {
            Rect s = layout.search();
            graphics.fill(s.x(), s.y(), s.right(), s.bottom(), TabletStyle.PANEL);
            graphics.fill(s.x(), s.bottom() - 1, s.right(), s.bottom(), TabletStyle.EDGE_DIM);
            Component count = Component.translatable("tablet.mantahcorp.results", visibleRows.size());
            TabletStyle.text(graphics, font, count, s.x() + 2, s.bottom() + 3, s.width() - 4, TabletStyle.TEXT_MUTED);
        }
        drawRows(graphics, mouseX, mouseY);
    }

    private void drawStatistics(GuiGraphics graphics) {
        Rect area = layout.stats();
        int[] values = view == null ? new int[4]
                : new int[]{view.dinosaurs(), view.units(), view.areas(), view.openIncidents()};
        String[] keys = {"dinosaurs", "units", "areas", "incidents"};
        int gap = 3;
        int tile = (area.width() - 3 * gap) / 4;
        for (int i = 0; i < 4; i++) {
            int x = area.x() + i * (tile + gap);
            boolean alarm = i == 3 && values[i] > 0;
            graphics.fill(x, area.y(), x + tile, area.bottom(), TabletStyle.PANEL);
            graphics.fill(x, area.bottom() - 1, x + tile, area.bottom(),
                    alarm ? TabletStyle.color(TabletRow.Tone.ALERT) : TabletStyle.EDGE_DIM);
            Component value = view == null ? Component.literal("-") : Component.literal(Integer.toString(values[i]));
            TabletStyle.text(graphics, font, value, x + 5, area.y() + 4, tile - 8,
                    alarm ? TabletStyle.color(TabletRow.Tone.ALERT) : TabletStyle.TEXT_BRIGHT);
            TabletStyle.text(graphics, font, Component.translatable("tablet.mantahcorp.stat." + keys[i]),
                    x + 5, area.y() + 14, tile - 8, TabletStyle.TEXT_MUTED);
        }
    }

    private void drawRows(GuiGraphics graphics, int mouseX, int mouseY) {
        Rect area = layout.list();
        if (view == null || visibleRows.isEmpty()) {
            String key = view == null ? "connecting" : query.isBlank()
                    ? "empty." + section.name().toLowerCase(Locale.ROOT) : "no_matches";
            TabletStyle.text(graphics, font, Component.translatable("tablet.mantahcorp." + key),
                    area.x() + 4, area.y() + 6, area.width() - 8, TabletStyle.TEXT_MUTED);
            return;
        }
        int rowWidth = area.width() - 5;
        graphics.enableScissor(area.x(), area.y(), area.right(), area.bottom());
        int first = (int) (scroll / TabletLayout.LIST_ROW);
        int last = Math.min(visibleRows.size(), first + area.height() / TabletLayout.LIST_ROW + 2);
        for (int i = first; i < last; i++) {
            TabletRow row = visibleRows.get(i);
            int y = area.y() + i * TabletLayout.LIST_ROW - (int) scroll;
            boolean isSelected = row.id().filter(selected::contains).isPresent();
            boolean hovered = selectable(row) && area.contains(mouseX, mouseY) && mouseY >= y && mouseY < y + TabletLayout.LIST_ROW - 2;
            int color = TabletStyle.color(row.tone());
            graphics.fill(area.x(), y, area.x() + rowWidth, y + TabletLayout.LIST_ROW - 2,
                    isSelected || hovered ? TabletStyle.PANEL_LIT : TabletStyle.PANEL);
            graphics.fill(area.x(), y, area.x() + 2, y + TabletLayout.LIST_ROW - 2, color);

            int statusWidth = Math.min(font.width(row.status()), rowWidth / 3);
            int titleWidth = rowWidth - 12 - (statusWidth > 0 ? statusWidth + 6 : 0);
            TabletStyle.text(graphics, font, row.title(), area.x() + 6, y + 2, titleWidth, TabletStyle.TEXT_BRIGHT);
            TabletStyle.text(graphics, font, row.status(), area.x() + rowWidth - statusWidth - 4, y + 2, statusWidth, color);
            TabletStyle.text(graphics, font, row.detail(), area.x() + 6, y + 12, rowWidth - 12, TabletStyle.TEXT_MUTED);
        }
        graphics.disableScissor();

        int max = maxScroll();
        if (max > 0) {
            int track = area.height();
            int thumb = Math.max(12, track * track / (track + max));
            int top = area.y() + (int) ((track - thumb) * scroll / max);
            graphics.fill(area.right() - 3, area.y(), area.right(), area.bottom(), TabletStyle.PANEL);
            graphics.fill(area.right() - 3, top, area.right(), top + thumb, TabletStyle.EDGE);
        }
    }

    private int maxScroll() {
        return Math.max(0, visibleRows.size() * TabletLayout.LIST_ROW - 2 - layout.list().height());
    }

    private boolean selectable(TabletRow row) {
        return !actionButtons.isEmpty() && row.id().isPresent();
    }

    // --- Input ---

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (button == 0 && layout.list().contains(mouseX, mouseY)) {
            int index = (int) ((mouseY - layout.list().y() + scroll) / TabletLayout.LIST_ROW);
            if (index < visibleRows.size() && selectable(visibleRows.get(index))) {
                selected.clear();
                selected.add(visibleRows.get(index).id().orElseThrow());
                refreshControls();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (layout.list().contains(mouseX, mouseY)) {
            scroll = Mth.clamp(scroll - scrollY * TabletLayout.LIST_ROW, 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
