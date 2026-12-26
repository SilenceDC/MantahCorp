package com.silencedc.mantahcorp.client.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.client.dome.DomeScreens;
import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;
import com.silencedc.mantahcorp.client.tracking.MapView;
import com.silencedc.mantahcorp.client.tracking.TrackingClient;
import com.silencedc.mantahcorp.network.TabletPayloads.Perform;
import com.silencedc.mantahcorp.network.TabletPayloads.ViewSection;
import com.silencedc.mantahcorp.network.TrackingPayloads.Bring;
import com.silencedc.mantahcorp.tablet.TabletAction;
import com.silencedc.mantahcorp.tablet.TabletRow;
import com.silencedc.mantahcorp.tablet.TabletSection;
import com.silencedc.mantahcorp.tablet.TabletView;
import com.silencedc.mantahcorp.tracking.MapData;
import com.silencedc.mantahcorp.vehicle.VehicleEntity;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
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
    /** A hand is never quite still. So many pixels are still a click. */
    private static final double CLICK = 3;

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
    @Nullable
    private MapView map;
    /** A dinosaur to show on the map as soon as it is loaded. */
    @Nullable
    private UUID wanted;
    /** A dinosaur that waits for a click on the map, which says where to bring it. */
    @Nullable
    private UUID bringing;
    /** Somebody chooses where a car or the convoy goes. */
    @Nullable
    private DrivePlan drive;
    private TabletButton go;
    private TabletButton heading;
    private TabletButton formation;
    /** Where the left button went down on the map. A click only counts if the mouse did not move the map. */
    private boolean pressed;
    private double moved;
    /** The last click was on rock. */
    private boolean noFloor;

    public TabletScreen(TabletSection first) {
        this();
        section = first;
    }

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
        go = null;
        heading = null;
        formation = null;
        navigation.clear();
        for (TabletSection target : TabletSection.values()) {
            navigation.add(addRenderableWidget(new TabletButton(layout.navRow(target.ordinal(), TabletSection.values().length),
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
            findOnMap();
            refreshControls();
        });
        addRenderableWidget(search);

        addFooter();
        if (section == TabletSection.MAP) {
            if (map == null) {
                map = new MapView(layout.map());
            }
            map.place(layout.map());
        }

        if (!subscribed) {
            subscribed = true;
            PacketDistributor.sendToServer(new ViewSection(Optional.of(section)));
        }
        refreshControls();
    }

    private int footerRows() {
        return switch (section) {
            case CONTROL, DOMES, DINOSAURS, BEHAVIOR -> 3;
            case MEDICAL, UNITS, WORKSHOP, INFRASTRUCTURE, PADDOCKS, MAP, SUPPLY, VEHICLES -> 2;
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
            case MEDICAL -> {
                addAction(0, 0, 3, TabletAction.MEDICAL_DISPATCH);
                addAction(1, 0, 3, TabletAction.MEDICAL_BAY);
                addAction(2, 0, 3, TabletAction.MEDICAL_QUARANTINE);
                addAction(0, 1, 3, TabletAction.MEDICAL_RETURN);
                addAction(1, 1, 3, TabletAction.MEDICAL_DISMISS);
                responseMode = addRenderableWidget(new TabletButton(layout.footerCell(2, 1, 3), Component.empty(),
                        () -> send(TabletAction.TOGGLE_AUTOMATIC_MEDICINE, Util.NIL_UUID)));
            }
            case RECORDS -> {
                addAction(0, 0, 1, TabletAction.CLEAR_REPORTS);
            }
            case BARRIERS -> {
                addAction(0, 0, 3, TabletAction.BARRIER_OFF);
                addAction(1, 0, 3, TabletAction.BARRIER_ALL_OFF);
                addAction(2, 0, 3, TabletAction.SEA_GATE);
            }
            case BEHAVIOR -> {
                addAction(0, 0, 3, TabletAction.BEHAVIOR_TEST);
                addAction(1, 0, 3, TabletAction.BEHAVIOR_PLAY);
                addAction(2, 0, 3, TabletAction.BEHAVIOR_TEACH);
                addAction(0, 1, 3, TabletAction.BEHAVIOR_CALL);
                addAction(1, 1, 3, TabletAction.BEHAVIOR_SUIT);
                addAction(2, 1, 3, TabletAction.DINOSAUR_PROFILE);
                addAction(0, 2, 1, TabletAction.BEHAVIOR_COLLAR);
            }
            case VEHICLES -> {
                addAction(0, 0, 3, TabletAction.VEHICLE_DRIVE);
                addAction(1, 0, 3, TabletAction.VEHICLE_COME);
                addAction(2, 0, 3, TabletAction.VEHICLE_STOP);
                addAction(0, 1, 1, TabletAction.VEHICLE_CONVOY);
            }
            case SUPPLY -> {
                addAction(0, 0, 2, TabletAction.SUPPLY_CALL);
                addAction(1, 0, 2, TabletAction.SUPPLY_BRING);
                addAction(0, 1, 2, TabletAction.FEEDER_PREVIOUS);
                addAction(1, 1, 2, TabletAction.FEEDER_NEXT);
            }
            case RESEARCH -> addAction(0, 0, 1, TabletAction.RESEARCH_START);
            case WORKSHOP -> {
                addSelectAll();
                addAction(1, 0, 3, TabletAction.UNIT_SERVICE);
                addAction(2, 0, 3, TabletAction.UPGRADE_CANCEL);
                addAction(0, 1, 4, TabletAction.UPGRADE_BATTERY);
                addAction(1, 1, 4, TabletAction.UPGRADE_ARMOR);
                addAction(2, 1, 4, TabletAction.UPGRADE_SERVOS);
                addAction(3, 1, 4, TabletAction.UPGRADE_SENSORS);
            }
            case POWER -> addAction(0, 0, 1, TabletAction.POWER_TEST);
            case SETTINGS -> {
                addAction(0, 0, 2, TabletAction.SETTING_PREVIOUS);
                addAction(1, 0, 2, TabletAction.SETTING_NEXT);
            }
            case PERSONNEL -> {
                addAction(0, 0, 2, TabletAction.PERSON_ACCESS);
                addAction(1, 0, 2, TabletAction.PERSON_REVOKE);
            }
            case PADDOCKS -> {
                addAction(0, 0, 2, TabletAction.AREA_DETAILS);
                addAction(1, 0, 2, TabletAction.AREA_SEAL);
                addAction(0, 1, 1, TabletAction.AREA_RESPONSE);
            }
            case DINOSAURS -> {
                addAction(0, 0, 2, TabletAction.DINOSAUR_PROFILE);
                addAction(1, 0, 2, TabletAction.DINOSAUR_MAP);
                addAction(0, 1, 2, TabletAction.DINOSAUR_BRING_ME);
                addAction(1, 1, 2, TabletAction.DINOSAUR_SEDATE);
                addAction(0, 2, 2, TabletAction.DINOSAUR_REMOVE);
                addAction(1, 2, 2, TabletAction.DINOSAUR_REMOVE_ALL);
            }
            case MAP -> {
                if (drive != null) {
                    int columns = drive.isConvoy() ? 4 : 3;
                    heading = addRenderableWidget(new TabletButton(layout.footerCell(0, 0, columns), Component.empty(), () -> {
                        drive.turn();
                        refreshControls();
                    }));
                    if (drive.isConvoy()) {
                        formation = addRenderableWidget(new TabletButton(layout.footerCell(1, 0, columns), Component.empty(), () -> {
                            drive.abreast = !drive.abreast;
                            refreshControls();
                        }));
                    }
                    go = addRenderableWidget(new TabletButton(layout.footerCell(columns - 2, 0, columns), Component.translatable("tablet.mantahcorp.map.go"), () -> {
                        PacketDistributor.sendToServer(drive.order());
                        onClose(); // Nobody wants to look at a tablet while the car drives off.
                    }));
                    addRenderableWidget(new TabletButton(layout.footerCell(columns - 1, 0, columns), Component.translatable("tablet.mantahcorp.map.cancel"), () -> open(TabletSection.VEHICLES)));
                } else {
                    addAction(0, 0, 3, TabletAction.DINOSAUR_PROFILE);
                    addAction(1, 0, 3, TabletAction.DINOSAUR_BRING);
                    addAction(2, 0, 3, TabletAction.DINOSAUR_SEDATE);
                }
                addRenderableWidget(new TabletButton(layout.footerCell(0, 1, 3), Component.translatable("tablet.mantahcorp.map.me"),
                        () -> {
                            map.center(minecraft.player.getX(), minecraft.player.getZ());
                            map.showLevelOf(minecraft.player.getX(), minecraft.player.getY(), minecraft.player.getZ());
                        }));
                Rect corner = layout.map();
                addRenderableWidget(new TabletButton(new Rect(corner.right() - 44, corner.y() + 2, 42, 12), Component.translatable("tablet.mantahcorp.map.up"), () -> map.up()));
                addRenderableWidget(new TabletButton(new Rect(corner.right() - 44, corner.y() + 16, 42, 12), Component.translatable("tablet.mantahcorp.map.down"), () -> map.down()));
                addRenderableWidget(new TabletButton(layout.footerCell(1, 1, 3), Component.translatable("tablet.mantahcorp.map.closer"), () -> map.zoom(1)));
                addRenderableWidget(new TabletButton(layout.footerCell(2, 1, 3), Component.translatable("tablet.mantahcorp.map.farther"), () -> map.zoom(-1)));
            }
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
                TabletAction[] climates = {TabletAction.DOME_TROPICAL, TabletAction.DOME_RAINFOREST, TabletAction.DOME_DESERT,
                        TabletAction.DOME_ARCTIC, TabletAction.DOME_SWAMP, TabletAction.DOME_REDWOOD};
                for (int i = 0; i < climates.length; i++) {
                    addAction(i % 3, i / 3, 3, climates[i]);
                }
                addAction(0, 2, 4, TabletAction.DOME_WEATHER);
                addAction(1, 2, 4, TabletAction.DOME_SKY);
                addAction(2, 2, 4, TabletAction.DOME_HOLOGRAMS);
                addAction(3, 2, 4, TabletAction.DOME_PANEL);
            }
            case UNITS -> {
                addSelectAll();
                addAction(1, 0, 3, TabletAction.ORDER_FOLLOW);
                addAction(2, 0, 3, TabletAction.ORDER_STAY);
                addAction(0, 1, 4, TabletAction.ORDER_PATROL);
                addAction(1, 1, 4, TabletAction.ORDER_ROUNDS);
                addAction(2, 1, 4, TabletAction.ORDER_CHARGE);
                addAction(3, 1, 4, TabletAction.ORDER_STANDBY);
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
                    if (action == TabletAction.VEHICLE_CONVOY) {
                        TrackingClient.openConvoy();
                    } else if (action.isGeneral()) {
                        send(action, Util.NIL_UUID);
                    } else if (action.isScreen()) {
                        selected.stream().findFirst().ifPresent(target -> openScreen(action, target));
                    } else {
                        selected.forEach(target -> send(action, target));
                    }
                })), action);
    }

    private void openScreen(TabletAction action, UUID target) {
        switch (action) {
            case DOME_PANEL -> DomeScreens.climate(target);
            case AREA_DETAILS -> TrackingClient.openArea(target);
            case DINOSAUR_PROFILE -> TrackingClient.openDinosaur(target);
            case DINOSAUR_MAP -> {
                open(TabletSection.MAP);
                wanted = target;
            }
            case VEHICLE_DRIVE -> chooseRoute(new DrivePlan(target));
            case DINOSAUR_BRING -> {
                bringing = target.equals(bringing) ? null : target;
                refreshControls();
            }
            default -> { }
        }
    }

    /** Shows the map, and the next click on it says where to drive. */
    public void chooseRoute(DrivePlan plan) {
        open(TabletSection.MAP);
        drive = plan;
        rebuildWidgets();
    }

    private void find(MapData.Marker marker) {
        map.center(marker.x() + 0.5, marker.z() + 0.5);
        map.showLevelOf(marker.x() + 0.5, marker.y(), marker.z() + 0.5);
        selected.clear();
        selected.add(marker.id());
    }

    /** Typing a name moves the map there. */
    private void findOnMap() {
        if (section == TabletSection.MAP && map != null && !query.isBlank()) {
            String text = query.toLowerCase(Locale.ROOT).trim();
            markers().stream().filter(marker -> (marker.name() + " " + marker.detail()).toLowerCase(Locale.ROOT).contains(text))
                    // Dinosaurs before units.
                    .min(Comparator.comparing(MapData.Marker::kind)).ifPresent(this::find);
        }
    }

    private List<MapData.Marker> markers() {
        return view == null ? List.of() : view.map().map(MapData::markers).orElse(List.of());
    }

    private Optional<MapData.Marker> selectedMarker() {
        return markers().stream().filter(marker -> selected.contains(marker.id())).findFirst();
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
        subscribed = false; // It may come back, after a screen that was opened from here.
        if (map != null) {
            map.close();
        }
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
        wanted = null;
        bringing = null;
        drive = null;
        PacketDistributor.sendToServer(new ViewSection(Optional.of(section)));
        rebuildWidgets(); // Each page has its own buttons.
    }

    /** Accepts an update from the server. A late answer for a page that was left is ignored. */
    void show(TabletView update) {
        if (update.section() == section) {
            view = update;
            filterRows();
            // The car somebody sits in is the one they mean.
            if (section == TabletSection.VEHICLES && selected.isEmpty() && minecraft.player.getVehicle() instanceof VehicleEntity vehicle
                    && visibleRows.stream().anyMatch(row -> row.id().filter(vehicle.getUUID()::equals).isPresent())) {
                selected.add(vehicle.getUUID());
            }
            if (section == TabletSection.MAP && map != null) {
                map.show(update.map().orElse(null));
                if (wanted != null) {
                    UUID target = wanted;
                    markers().stream().filter(marker -> marker.id().equals(target)).findFirst().ifPresent(this::find);
                }
            }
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
        if (section == TabletSection.MAP) {
            selected.removeIf(id -> markers().stream().noneMatch(marker -> marker.id().equals(id)));
            return;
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
        actionButtons.forEach((button, action) -> button.active = (!selected.isEmpty() || action.isGeneral()) && permits(action)
                && (section != TabletSection.MAP || selectedMarker().filter(marker -> marker.kind() == MapData.Kind.DINOSAUR).isPresent()));
        actionButtons.forEach((button, action) -> button.selected = action == TabletAction.DINOSAUR_BRING && bringing != null);
        if (drive != null && go != null) {
            go.active = drive.isPlaced();
            heading.selected = drive.heading >= 0;
            heading.setMessage(drive.headingText());
            if (formation != null) {
                formation.setMessage(Component.translatable("tablet.mantahcorp.map." + (drive.abreast ? "abreast" : "column")));
            }
        }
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
            responseMode.setMessage(Component.translatable("tablet.mantahcorp." + (section == TabletSection.MEDICAL ? "medicine." : "response.") + mode));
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
            Component count = section == TabletSection.MAP ? Component.empty() : Component.translatable("tablet.mantahcorp.results", visibleRows.size());
            TabletStyle.text(graphics, font, count, s.x() + 2, s.bottom() + 3, s.width() - 4, TabletStyle.TEXT_MUTED);
        }
        if (section == TabletSection.MAP) {
            drawMap(graphics, mouseX, mouseY);
        } else {
            drawRows(graphics, mouseX, mouseY);
        }
    }

    private void drawMap(GuiGraphics graphics, int mouseX, int mouseY) {
        if (map == null) {
            return;
        }
        map.render(graphics, font, mouseX, mouseY, selected.stream().findFirst().orElse(null));
        Rect a = map.area();
        Component level = map.isUnderground() ? Component.translatable("tablet.mantahcorp.map.level", map.level()) : Component.translatable("tablet.mantahcorp.map.surface");
        int wide = font.width(level) + 6;
        graphics.fill(a.x() + 2, a.y() + 2, a.x() + 2 + wide, a.y() + 14, 0xE00A1630);
        TabletStyle.text(graphics, font, level, a.x() + 5, a.y() + 4, wide, map.isUnderground() ? TabletStyle.TEXT_BRIGHT : TabletStyle.TEXT_MUTED);
        Rect info = layout.mapInfo();
        MapData.Marker marker = selectedMarker().or(() -> map.markerAt(mouseX, mouseY)).orElse(null);
        Component text;
        if (drive != null) {
            drive.render(graphics, map.projection());
            text = Component.translatable("tablet.mantahcorp.map." + (noFloor ? "no_floor" : drive.isPlaced() ? "drive_ready" : "drive"));
            marker = null;
        } else if (bringing != null) {
            text = Component.translatable("tablet.mantahcorp.map." + (noFloor ? "no_floor" : "where"));
            marker = null;
        } else if (marker != null) {
            text = Component.translatable(marker.live() ? "tablet.mantahcorp.map.selected" : "tablet.mantahcorp.map.last_seen", marker.name(), marker.detail(),
                    Component.translatable("tablet.mantahcorp.status." + marker.status()), marker.x() + ", " + marker.y() + ", " + marker.z());
        } else if (wanted != null && view != null) {
            text = Component.translatable("tablet.mantahcorp.map.not_tracked");
        } else {
            text = Component.translatable("tablet.mantahcorp.map.hint", (int) Math.floor(map.worldX(mouseX)), (int) Math.floor(map.worldZ(mouseY)));
        }
        TabletStyle.text(graphics, font, text, info.x() + 2, info.y() + 2, info.width() - 4, marker == null ? TabletStyle.TEXT_MUTED : TabletStyle.color(marker.tone()));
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
        if (section == TabletSection.MAP) {
            if (map == null || !map.area().contains(mouseX, mouseY)) {
                return false;
            }
            if (button == 1 && drive != null && drive.isPlaced()) {
                drive.lookAt(map.worldX(mouseX), map.worldZ(mouseY));
                refreshControls();
                return true;
            }
            // What it means shows when the button comes up again: a click, or the end of a drag.
            pressed = button == 0;
            moved = 0;
            return pressed;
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
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && pressed) {
            pressed = false;
            if (moved <= CLICK && section == TabletSection.MAP && map != null && map.area().contains(mouseX, mouseY)) {
                clickMap(mouseX, mouseY);
                return true;
            }
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void clickMap(double mouseX, double mouseY) {
        wanted = null;
        int x = (int) Math.floor(map.worldX(mouseX));
        int z = (int) Math.floor(map.worldZ(mouseY));
        Optional<Integer> y = Optional.empty();
        if (map.isUnderground() && (drive != null || bringing != null)) {
            var floor = map.floorAt(x, z);
            if (floor.isEmpty()) {
                noFloor = true;
                return;
            }
            y = Optional.of(floor.getAsInt());
        }
        noFloor = false;
        if (drive != null) {
            drive.place(x, y, z);
        } else if (bringing != null) {
            PacketDistributor.sendToServer(new Bring(bringing, x, y, z));
            bringing = null;
        } else {
            selected.clear();
            map.markerAt(mouseX, mouseY).ifPresent(marker -> selected.add(marker.id()));
        }
        refreshControls();
    }

    @Override
    public void tick() {
        if (section == TabletSection.MAP && map != null) {
            TrackingClient.readTerrain(map.level());
        }
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (section == TabletSection.MAP && map != null && pressed) {
            moved += Math.abs(dragX) + Math.abs(dragY);
            if (moved > CLICK) {
                wanted = null; // No longer follow it.
                map.drag(dragX, dragY);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (section == TabletSection.MAP) {
            if (map != null && map.area().contains(mouseX, mouseY) && scrollY != 0) {
                if (hasShiftDown()) {
                    map.step((int) Math.signum(scrollY));
                } else {
                    map.zoom((int) Math.signum(scrollY), mouseX, mouseY);
                }
            }
            return true;
        }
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
