package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.center.CameraRecord;
import com.silencedc.mantahcorp.center.CenterOrder;
import com.silencedc.mantahcorp.center.ConsoleBlock;
import com.silencedc.mantahcorp.center.Overview;
import com.silencedc.mantahcorp.center.ScreenBlockEntity;
import com.silencedc.mantahcorp.center.ScreenState;
import com.silencedc.mantahcorp.control.ControlTool;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.network.CenterPayloads;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.SecurityUnit;
import com.silencedc.mantahcorp.robot.DroneEntity;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.security.UnitOrder;
import com.silencedc.mantahcorp.security.UnitRecord;
import com.silencedc.mantahcorp.security.UnitType;
import com.silencedc.mantahcorp.tablet.OverviewBuilder;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * The security command center: consoles, the walls of monitors they belong to, and the orders given there.
 * Whoever works at a console or stands near a lit screen gets an {@link Overview}, made at most once a second
 * and only if something changed. With nobody near, it costs nothing.
 */
public final class CommandCenter {
    private static final int INTERVAL = 20;
    private static final double CONSOLE_REACH = 8;
    /** A console finds a screen this close by itself. */
    private static final double SCREEN_REACH = 32;
    private static final double SEEN_FROM = 64;
    /** Large screens are pointed at from some way off, and their corner can be another twenty blocks away. */
    private static final double TOUCHED_FROM = 56;
    /** Several units sent to one place stand this far apart. */
    private static final int APART = 4;
    private static final int LEARN_AT = 200;
    /** From the person who gives the order. */
    private static final int FARTHEST = 4096;
    private static final int WAKE_INTERVAL = 10;
    /** In real milliseconds, because loading land does not care how fast the game runs. */
    private static final long WAKES_WITHIN = 15_000;

    private record Session(ServerPlayer player, BlockPos console, ServerLevel level) {}

    /** An order for places or robots that have to be loaded first. */
    private record Waiting(ServerPlayer player, ServerLevel level, CenterOrder order, long until) {}

    private final List<Waiting> waiting = new ArrayList<>();
    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Session> sessions = new HashMap<>();
    /** What each player was sent last, as the state of the data it was made from. */
    private final Map<UUID, Integer> sent = new HashMap<>();
    private final CameraFeeds feeds;
    private long started = -1;

    CommandCenter(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
        this.feeds = new CameraFeeds(facility);
    }

    // --- Consoles and screens ---

    /** Every screen the facility knows, by its lowest corner. */
    public List<DeviceRecord> screens() {
        return data.devices().stream().filter(device -> device.type() == Type.SCREEN).toList();
    }

    /** The screen a console was connected to, or else the nearest. */
    public Optional<ScreenBlockEntity> screenOf(ServerLevel level, BlockPos console) {
        Optional<ScreenBlockEntity> chosen = facility.devices().at(level, console).filter(device -> !device.name().isEmpty())
                .flatMap(device -> screenAt(level, BlockPos.of(Long.parseLong(device.name()))));
        return chosen.or(() -> screens().stream().filter(device -> device.isIn(level) && device.pos().closerThan(console, SCREEN_REACH))
                .sorted(Comparator.comparingDouble(device -> device.pos().distSqr(console)))
                .map(device -> screenAt(level, device.pos())).flatMap(Optional::stream).findFirst());
    }

    /** The screen that one monitor block is part of. */
    public Optional<ScreenBlockEntity> screenAt(ServerLevel level, BlockPos pos) {
        return screens().stream().filter(device -> device.isIn(level) && device.pos().closerThan(pos, 40) && level.isLoaded(device.pos()))
                .map(device -> level.getBlockEntity(device.pos())).filter(ScreenBlockEntity.class::isInstance).map(ScreenBlockEntity.class::cast)
                .filter(screen -> screen.contains(pos)).findFirst();
    }

    public void connect(ServerLevel level, BlockPos console, BlockPos monitor) {
        facility.devices().rename(level, console, Long.toString(monitor.asLong()));
    }

    /** @param window in a window of its own instead of on the wall */
    public void open(ServerPlayer player, BlockPos console, boolean window) {
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            ControlTool.tell(player, "denied");
            return;
        }
        ServerLevel level = player.serverLevel();
        if (!facility.power().isOn(level, console)) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.center.no_power"), true);
            return;
        }
        ScreenBlockEntity screen = screenOf(level, console).orElse(null);
        if (screen == null) {
            player.displayClientMessage(Component.translatable("message.mantahcorp.center.no_screen"), true);
            return;
        }
        sessions.put(player.getUUID(), new Session(player, console.immutable(), level));
        sent.remove(player.getUUID());
        level.playSound(null, console, ModSounds.CONSOLE_ON.get(), SoundSource.BLOCKS, 0.7F, 1);
        PacketDistributor.sendToPlayer(player, new CenterPayloads.OpenCenter(console, screen.getBlockPos(), screen.width(), screen.height(), screen.state(), window));
        send(player, level);
    }

    public void leave(UUID player) {
        sessions.remove(player);
        sent.remove(player);
    }

    public int operators() {
        return sessions.size();
    }

    /** The operator changed what is on the screen, or just says that somebody is still there. */
    public void working(ServerPlayer player, BlockPos console, ScreenState state) {
        Session session = sessions.get(player.getUUID());
        if (session == null || !session.console.equals(console)) {
            return;
        }
        ScreenState checked = state.checked();
        screenOf(session.level, console).ifPresent(screen -> screen.show(checked));
        watch(player, checked);
    }

    /** Somebody changed a screen by pointing at it. The client is never trusted, so all of it is checked. */
    public void touch(ServerPlayer player, BlockPos screen, ScreenState state) {
        if (facility.accessOf(player).allows(AccessLevel.STAFF) && player.distanceToSqr(screen.getCenter()) < TOUCHED_FROM * TOUCHED_FROM
                && player.serverLevel().isLoaded(screen) && player.serverLevel().getBlockEntity(screen) instanceof ScreenBlockEntity shown && shown.isPowered()) {
            shown.show(state.checked());
            watch(player, shown.state());
        }
    }

    private void watch(ServerPlayer player, ScreenState state) {
        if (state.page() == ScreenState.Page.CAMERAS) {
            state.camera().filter(id -> data.camera(id) != null).ifPresent(id -> feeds.watch(player.getUUID(), id, facility.now()));
        }
    }

    // --- Every second ---

    void tick(long now) {
        if (started < 0) {
            started = now;
        } else if (now - started == LEARN_AT) {
            facility.archive().learnFromRegister();
        }
        feeds.tick(now);
        if (now % WAKE_INTERVAL == 0 && !waiting.isEmpty()) {
            answerWaiting(Util.getMillis());
        }
        if (now % INTERVAL != 0) {
            return;
        }
        sessions.entrySet().removeIf(entry -> {
            Session session = entry.getValue();
            ServerPlayer player = session.player;
            return player.isRemoved() || !player.isAlive() || player.serverLevel() != session.level
                    || player.distanceToSqr(session.console.getCenter()) > CONSOLE_REACH * CONSOLE_REACH
                    || !(session.level.getBlockState(session.console).getBlock() instanceof ConsoleBlock) || !facility.power().isOn(session.level, session.console);
        });
        Map<String, Overview> made = new HashMap<>();
        Set<UUID> looking = new HashSet<>();
        List<DeviceRecord> screens = screens();
        for (ServerPlayer player : facility.server().getPlayerList().getPlayers()) {
            boolean works = sessions.containsKey(player.getUUID());
            boolean sees = false;
            for (DeviceRecord device : screens) {
                if (device.isIn(player.level()) && player.distanceToSqr(device.pos().getCenter()) < SEEN_FROM * SEEN_FROM && player.serverLevel().isLoaded(device.pos())
                        && player.serverLevel().getBlockEntity(device.pos()) instanceof ScreenBlockEntity screen) {
                    sees = true;
                    if (!works) {
                        watch(player, screen.state());
                    }
                }
            }
            if (works || sees) {
                looking.add(player.getUUID());
                int revision = revision(player);
                if (!Integer.valueOf(revision).equals(sent.get(player.getUUID()))) {
                    sent.put(player.getUUID(), revision);
                    String dimension = player.level().dimension().location().toString();
                    Overview overview = made.computeIfAbsent(dimension, d -> OverviewBuilder.build(facility, d));
                    PacketDistributor.sendToPlayer(player, new CenterPayloads.ShowOverview(overview.seenBy(facility.accessOf(player))));
                }
            }
        }
        sent.keySet().retainAll(looking);
    }

    private void send(ServerPlayer player, ServerLevel level) {
        sent.put(player.getUUID(), revision(player));
        PacketDistributor.sendToPlayer(player, new CenterPayloads.ShowOverview(
                OverviewBuilder.build(facility, level.dimension().location().toString()).seenBy(facility.accessOf(player))));
    }

    /** Changes whenever the picture would. */
    private int revision(ServerPlayer player) {
        int sum = facility.accessOf(player).ordinal() + 31 * player.level().dimension().location().hashCode();
        for (Topic topic : Topic.values()) {
            sum = sum * 31 + data.revision(topic);
        }
        return sum;
    }

    /** The last whole picture of a camera that somebody watches. */
    public Optional<byte[]> picture(UUID camera) {
        return feeds.picture(camera);
    }

    /** Cameras that are being drawn right now. */
    public int feeds() {
        return feeds.active();
    }

    // --- Orders ---

    /** Applies an order. The client is never trusted: access is checked here, every time, and so is every number. */
    public void order(ServerPlayer player, CenterOrder order) {
        if (!facility.accessOf(player).allows(order.kind().required()) || order.units().size() > CenterOrder.MOST_UNITS || order.points().size() > CenterOrder.MOST_POINTS) {
            return;
        }
        if (order.points().stream().anyMatch(point -> player.blockPosition().distManhattan(point.atY(player.getBlockY())) > FARTHEST)) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.center.too_far", FARTHEST));
            return;
        }
        if (isAsleep(player.serverLevel(), order)) {
            waiting.removeIf(other -> other.player == player && other.order.equals(order)); // An impatient click.
            waiting.add(new Waiting(player, player.serverLevel(), order, Util.getMillis() + WAKES_WITHIN));
            wake(player.serverLevel(), order);
            player.sendSystemMessage(Component.translatable("message.mantahcorp.center.waking"));
            return;
        }
        carryOut(player, order);
    }

    // --- Places and robots where nobody is ---

    private static boolean hasPlaces(CenterOrder order) {
        return order.kind() == CenterOrder.Kind.MOVE || order.kind() == CenterOrder.Kind.PATROL || order.kind() == CenterOrder.Kind.BARRIER;
    }

    /** Robots that have to hear this order, in land that is not loaded. */
    private List<UnitRecord> sleepers(ServerLevel level, CenterOrder order) {
        Set<UUID> awake = new HashSet<>();
        facility.security().units().forEach(unit -> awake.add(unit.unitId()));
        List<UnitRecord> sleepers = new ArrayList<>(data.units().stream().filter(unit -> order.units().contains(unit.id()) && !awake.contains(unit.id()) && !facility.storage().isStored(unit.id())).toList());
        if (order.kind() == CenterOrder.Kind.BARRIER) {
            int drones = (int) data.units().stream().filter(unit -> unit.type() == UnitType.DRONE && order.units().contains(unit.id())).count();
            sleepers.addAll(facility.fences().missing(level, order.points().stream().map(Vec3::atBottomCenterOf).toList(), drones));
        }
        return sleepers;
    }

    private boolean isAsleep(ServerLevel level, CenterOrder order) {
        return hasPlaces(order) && order.points().stream().anyMatch(point -> !level.isLoaded(point.atY(level.getMinBuildHeight()))) || !sleepers(level, order).isEmpty();
    }

    private void wake(ServerLevel level, CenterOrder order) {
        if (hasPlaces(order)) {
            order.points().forEach(point -> facility.wayFinder().wake(level, point));
        }
        for (UnitRecord unit : sleepers(level, order)) {
            ServerLevel there = facility.levelOf(unit.lastPosition().dimension());
            if (there != null) {
                facility.wayFinder().wake(there, BlockPos.containing(unit.lastPosition().x(), unit.lastPosition().y(), unit.lastPosition().z()));
            }
        }
    }

    /** Orders are carried out as soon as everybody is awake, or with whoever is awake by then. */
    private void answerWaiting(long now) {
        for (Waiting order : List.copyOf(waiting)) {
            ServerPlayer player = order.player;
            if (player.isRemoved() || player.serverLevel() != order.level) {
                waiting.remove(order);
            } else if (now >= order.until || !isAsleep(order.level, order.order)) {
                waiting.remove(order);
                if (facility.accessOf(player).allows(order.order.kind().required())) {
                    carryOut(player, order.order);
                }
            } else {
                wake(order.level, order.order);
            }
        }
    }

    private void carryOut(ServerPlayer player, CenterOrder order) {
        // An order to a robot in storage calls it out first.
        order.units().forEach(facility.storage()::deploy);
        List<SecurityUnit> units = new ArrayList<>();
        for (SecurityUnit unit : facility.security().units()) {
            if (order.units().contains(unit.unitId())) {
                units.add(unit);
            }
        }
        long now = facility.now();
        switch (order.kind()) {
            case MOVE -> answer(player, "moved", move(player.serverLevel(), units, order.points()), units.size());
            case PATROL -> answer(player, "patrol", patrol(player.serverLevel(), units, order.points()), units.size());
            case BARRIER -> barrier(player, units, order.points());
            case BARRIER_OFF -> barriersOff(player, order.units());
            case STAY -> stand(player, units, UnitOrder.STAY);
            case ROUNDS -> stand(player, units, UnitOrder.ROUNDS);
            case INSPECT -> order.subject().filter(area -> data.area(area) != null).ifPresent(area -> answer(player, "patrol",
                    (int) units.stream().filter(unit -> unit.inspect(area)).count(), units.size()));
            case CHARGE -> stand(player, units, UnitOrder.CHARGE);
            case STANDBY -> stand(player, units, UnitOrder.STANDBY);
            case DISPATCH -> order.subject().ifPresent(dinosaur -> answer(player, "dispatched",
                    (int) units.stream().peek(unit -> {
                        if (unit instanceof SecurityRobot robot && robot.order() == UnitOrder.CHARGE) {
                            robot.order(UnitOrder.STAY, null); // Charging can wait if somebody picks this one.
                        }
                    }).filter(unit -> facility.security().dispatch(unit.unitId(), dinosaur)).count(), units.size()));
            case RECALL -> answer(player, "recalled", (int) units.stream().filter(unit -> facility.security().recall(unit.unitId(), now)).count(), units.size());
            case REINFORCE -> order.subject().ifPresent(dinosaur -> {
                UnitType type = UnitType.values()[Math.floorMod(order.a(), UnitType.values().length)];
                boolean worked = facility.security().reinforce(dinosaur, type);
                answer(player, type == UnitType.TRANSPORTER ? "truck" : "reinforced", worked ? 1 : 0, 1);
            });
            case CLEAR_REPORTS -> facility.archive().clearReports();
            case CAMERA_TURN -> camera(order, camera -> camera.turned(camera.yaw() + clamp(order.a()), camera.pitch() + clamp(order.b())));
            case CAMERA_RANGE -> camera(order, camera -> camera.seeing(camera.range() + clamp(order.a())));
            case CAMERA_ALERT -> camera(order, camera -> camera.alerting(CameraRecord.Alert.values()[(camera.alert().ordinal() + 1) % CameraRecord.Alert.values().length]));
            case CAMERA_NAME -> order.subject().ifPresent(id -> facility.cameras().rename(id, order.text()));
            case UNIT_NAME -> order.subject().ifPresent(id -> renameUnit(id, Areas.cleanName(order.text())));
        }
    }

    private static int clamp(int value) {
        return Math.max(-90, Math.min(90, value));
    }

    private void camera(CenterOrder order, UnaryOperator<CameraRecord> change) {
        order.subject().map(data::camera).ifPresent(camera -> facility.cameras().put(change.apply(camera)));
    }

    /** The robot has to know as well, or it would tell the facility its old name again. */
    private void renameUnit(UUID id, String name) {
        if (!name.isEmpty() && facility.renameUnit(id, name)) {
            facility.security().units().stream().filter(unit -> unit.unitId().equals(id)).findFirst().ifPresent(unit -> {
                if (unit instanceof Entity entity) {
                    entity.setCustomName(Component.literal(name));
                }
            });
        }
    }

    private void barrier(ServerPlayer player, List<SecurityUnit> units, List<BlockPos> points) {
        List<Vec3> line = points.stream().map(point -> facility.errands().ground(player.serverLevel(), point.getX(), point.getZ())).flatMap(Optional::stream).toList();
        List<DroneEntity> drones = units.stream().filter(DroneEntity.class::isInstance).map(DroneEntity.class::cast).toList();
        if (line.size() < points.size()) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.barrier.not_loaded"));
        } else if (drones.isEmpty() && !units.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.barrier.no_drones"));
        } else if (!line.isEmpty()) {
            player.sendSystemMessage(facility.fences().raise(player.serverLevel(), line, drones, line.getFirst()).message());
        }
    }

    private void barriersOff(ServerPlayer player, List<UUID> units) {
        int off;
        if (units.isEmpty()) {
            off = facility.fences().disableAll();
        } else {
            Set<UUID> barriers = new HashSet<>();
            for (SecurityUnit unit : facility.security().units()) {
                if (unit instanceof DroneEntity drone && units.contains(unit.unitId())) {
                    drone.wallId().ifPresent(barriers::add);
                    facility.security().assignmentOf(unit.unitId()).ifPresent(incident -> barriers.add(incident.dinosaurId()));
                }
            }
            off = (int) barriers.stream().filter(facility.fences()::disable).count();
        }
        player.sendSystemMessage(Component.translatable("message.mantahcorp.barrier.all_off", off));
    }

    private void stand(ServerPlayer player, List<SecurityUnit> units, UnitOrder order) {
        answer(player, "ordered", (int) units.stream().filter(unit -> unit.order(order, player.getUUID())).count(), units.size());
    }

    /** One place for all of them, spread out in a square around it. Returns how many go. */
    public int move(ServerLevel level, List<SecurityUnit> units, List<BlockPos> points) {
        if (points.isEmpty()) {
            return 0;
        }
        BlockPos middle = points.getFirst();
        int side = (int) Math.ceil(Math.sqrt(units.size()));
        int went = 0;
        for (int i = 0; i < units.size(); i++) {
            int x = middle.getX() + (int) Math.round((i % side - (side - 1) / 2.0) * APART);
            int z = middle.getZ() + (int) Math.round((i / side - (side - 1) / 2.0) * APART);
            Optional<Vec3> ground = facility.errands().ground(level, x, z).or(() -> facility.errands().ground(level, middle.getX(), middle.getZ()));
            if (isHere(level, units.get(i)) && ground.isPresent() && units.get(i).guard(BlockPos.containing(ground.get()))) {
                went++;
            }
        }
        return went;
    }

    /** They start at different points of the route, so they do not walk in a line. */
    public int patrol(ServerLevel level, List<SecurityUnit> units, List<BlockPos> points) {
        List<BlockPos> route = points.stream().map(point -> facility.errands().ground(level, point.getX(), point.getZ())).flatMap(Optional::stream).map(BlockPos::containing).toList();
        if (route.size() < 2) {
            return 0;
        }
        int went = 0;
        for (SecurityUnit unit : units) {
            List<BlockPos> own = new ArrayList<>(route);
            Collections.rotate(own, -(went * route.size() / Math.max(1, units.size())));
            if (isHere(level, unit) && unit.patrol(own)) {
                went++;
            }
        }
        return went;
    }

    private static boolean isHere(ServerLevel level, SecurityUnit unit) {
        return unit.unitPosition().dimension().equals(level.dimension().location().toString());
    }

    private static void answer(ServerPlayer player, String key, int worked, int asked) {
        player.sendSystemMessage(Component.translatable("message.mantahcorp.center." + (worked == 0 ? "nobody" : key), worked, asked));
    }
}
