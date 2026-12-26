package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.access.AccessLevel;
import com.silencedc.mantahcorp.access.PersonnelRecord;
import com.silencedc.mantahcorp.containment.AreaPurpose;
import com.silencedc.mantahcorp.containment.AreaResponse;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.Climate;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeWeather;
import com.silencedc.mantahcorp.facility.Behavior;
import com.silencedc.mantahcorp.facility.Chauffeur;
import com.silencedc.mantahcorp.facility.Convoys;
import com.silencedc.mantahcorp.facility.Errands;
import com.silencedc.mantahcorp.facility.Facility;
import com.silencedc.mantahcorp.facility.FacilitySettings;
import com.silencedc.mantahcorp.facility.Supplies;
import com.silencedc.mantahcorp.facility.Topic;
import com.silencedc.mantahcorp.facility.Workshop;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Upgrade;
import com.silencedc.mantahcorp.network.TabletPayloads;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import com.silencedc.mantahcorp.network.VehiclePayloads;
import com.silencedc.mantahcorp.sea.SeaWall;
import com.silencedc.mantahcorp.tracking.CollarRecord;
import com.silencedc.mantahcorp.vehicle.VehicleRecord;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Knows which players have a tablet open and on which page. A page is sent when opened and then only
 * after its data changed, at most twice a second. Closed tablets cost nothing.
 */
public final class TabletHub {
    static final int MIN_UPDATE_INTERVAL = 10;

    private static final class Session {
        final TabletSection section;
        /** One dinosaur or one area, or null for the whole page. */
        @Nullable
        final UUID subject;
        int sentRevision;
        long sentAt;

        Session(TabletSection section, @Nullable UUID subject) {
            this.section = section;
            this.subject = subject;
        }
    }

    private final Facility facility;
    private final Map<UUID, Session> sessions = new HashMap<>();

    public TabletHub(Facility facility) {
        this.facility = facility;
    }

    /** Opens a page, or switches to it. */
    public void view(ServerPlayer player, TabletSection section) {
        view(player, section, null);
    }

    /** Opens the profile of one dinosaur or area. */
    public void view(ServerPlayer player, TabletSection section, @Nullable UUID subject) {
        if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return;
        }
        Session session = new Session(section, subject);
        sessions.put(player.getUUID(), session);
        send(player, session, facility.now());
    }

    public void close(UUID playerId) {
        sessions.remove(playerId);
    }

    public int openTablets() {
        return sessions.size();
    }

    public void tick(long now) {
        for (Iterator<Map.Entry<UUID, Session>> it = sessions.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Session> entry = it.next();
            Session session = entry.getValue();
            if (now - session.sentAt < MIN_UPDATE_INTERVAL || session.sentRevision == revision(session.section)) {
                continue;
            }
            ServerPlayer player = facility.server().getPlayerList().getPlayer(entry.getKey());
            if (player == null) {
                it.remove();
            } else if (!facility.accessOf(player).allows(AccessLevel.STAFF)) {
                it.remove();
                PacketDistributor.sendToPlayer(player, TabletPayloads.CloseTablet.INSTANCE);
            } else {
                send(player, session, now);
            }
        }
    }

    private void inspected(ServerPlayer player, String key, UUID unit, UUID area) {
        player.sendSystemMessage(Component.translatable("message.mantahcorp.inspect." + key, facility.data().unit(unit).name(), facility.data().area(area).name()));
    }

    /** Applies a button press. The client is never trusted: access is checked here, every time. */
    public void perform(ServerPlayer player, TabletAction action, UUID target) {
        boolean setting = action == TabletAction.SETTING_NEXT || action == TabletAction.SETTING_PREVIOUS || action == TabletAction.POWER_TEST;
        if (setting ? !facility.maySet(player) : !facility.accessOf(player).allows(action.required())) {
            return;
        }
        switch (action) {
            case AUTHORIZE_RESPONSE -> facility.security().authorize(target);
            case STAND_DOWN -> facility.security().standDown(target);
            case TOGGLE_AUTOMATIC_RESPONSE -> facility.setAutomaticResponse(
                    !facility.security().automaticResponse(), player.getGameProfile().getName());
            case CONTROL_FOLLOW -> facility.mindControl().follow(target, player.getUUID());
            case CONTROL_STAY -> facility.mindControl().stay(target);
            case CONTROL_SLEEP -> facility.mindControl().sleep(target);
            case CONTROL_RELEASE -> facility.mindControl().release(target);
            case CONTROL_POWER -> facility.mindControl().chip(target)
                    .ifPresent(chip -> facility.mindControl().setActive(target, !chip.active()));
            case CONTROL_EMERGENCY -> facility.mindControl().emergencyStop(player.getGameProfile().getName());
            case CONTROL_HOME -> facility.homeOf(target).ifPresentOrElse(
                    home -> facility.mindControl().move(target, new FacilityPos(
                            facility.data().dinosaur(target).lastPosition().dimension(), home.x, home.y, home.z)),
                    () -> player.sendSystemMessage(Component.translatable("message.mantahcorp.control.no_home")));
            case DOOR_OPEN -> facility.doors().door(target).ifPresent(door -> facility.doors().setMode(target,
                    door.mode() == DoorMode.OPEN ? DoorMode.AUTOMATIC : DoorMode.OPEN));
            case DOOR_LOCK -> facility.doors().door(target).ifPresent(door -> facility.doors().setMode(target,
                    door.mode() == DoorMode.LOCKED ? DoorMode.AUTOMATIC : DoorMode.LOCKED));
            case DOOR_ACCESS -> {
                facility.doors().door(target).ifPresent(door -> facility.doors().setAccess(target, next(door.access())));
                facility.elevators().elevator(target).ifPresent(e -> facility.elevators().setAccess(target, next(e.access())));
            }
            case AREA_RESPONSE -> {
                ContainmentArea area = facility.data().area(target);
                if (area != null) {
                    AreaResponse[] all = AreaResponse.values();
                    facility.setAreaResponse(target, all[(area.response().ordinal() + 1) % all.length]);
                }
            }
            case AREA_SEAL -> {
                ContainmentArea area = facility.data().area(target);
                if (area != null && (!area.sealed() || facility.accessOf(player).allows(AccessLevel.SECURITY))) {
                    facility.areas().seal(target, !area.sealed(), player.getGameProfile().getName());
                }
            }
            case AREA_PURPOSE -> {
                ContainmentArea area = facility.data().area(target);
                if (area != null) {
                    AreaPurpose[] all = AreaPurpose.values();
                    facility.areas().dedicate(target, all[(area.purpose().ordinal() + 1) % all.length]);
                }
            }
            case AREA_PATROL_MORE -> facility.inspections().add(target).ifPresentOrElse(
                    unit -> inspected(player, "sent", unit.unitId(), target), () -> player.sendSystemMessage(Component.translatable("message.mantahcorp.inspect.nobody")));
            case AREA_PATROL_LESS -> facility.inspections().remove(target).ifPresent(unit -> inspected(player, "ended", unit.unitId(), target));
            case MEDICAL_DISPATCH -> medical(player, target, "dispatched", "already_in_care", facility.medical().dispatch(target, player.getGameProfile().getName()));
            case MEDICAL_BAY -> medical(player, target, "bay_assigned", "no_free_bay", facility.medical().nextBay(target));
            case MEDICAL_QUARANTINE -> medical(player, target, "quarantine_ordered", "no_quarantine", facility.medical().quarantine(target, player.getGameProfile().getName()));
            case MEDICAL_RETURN -> medical(player, target, "returning", "not_ready", facility.medical().release(target, player.getGameProfile().getName()));
            case MEDICAL_DISMISS -> facility.medical().dismiss(target, player.getGameProfile().getName());
            case TOGGLE_AUTOMATIC_MEDICINE -> facility.medical().setAutomatic(!facility.data().automaticMedicine(), player.getGameProfile().getName());
            case CLEAR_REPORTS -> facility.archive().clearReports();
            case PERSON_ACCESS -> access(player, target, next(facility.data().person(target) == null ? AccessLevel.NONE : facility.data().person(target).level()));
            case PERSON_REVOKE -> access(player, target, AccessLevel.NONE);
            case AREA_REMOVE -> {
                if (facility.areas().domeOf(target).isEmpty()) { // That one goes with its dome.
                    facility.removeArea(target);
                }
            }
            case DOME_TROPICAL -> climate(player, target, climate -> climate.with(ClimatePreset.TROPICAL));
            case DOME_RAINFOREST -> climate(player, target, climate -> climate.with(ClimatePreset.RAINFOREST));
            case DOME_DESERT -> climate(player, target, climate -> climate.with(ClimatePreset.DESERT));
            case DOME_ARCTIC -> climate(player, target, climate -> climate.with(ClimatePreset.ARCTIC));
            case DOME_SWAMP -> climate(player, target, climate -> climate.with(ClimatePreset.SWAMP));
            case DOME_REDWOOD -> climate(player, target, climate -> climate.with(ClimatePreset.REDWOOD));
            case DOME_WEATHER -> climate(player, target, TabletHub::nextWeather);
            case DOME_SKY -> facility.domes().dome(target).ifPresent(dome -> facility.domes().setSky(target, !dome.sky()));
            case DOME_HOLOGRAMS -> facility.domes().dome(target).ifPresent(dome -> facility.domes().setHolograms(target, !dome.holograms()));
            case DOME_PANEL, AREA_DETAILS, DINOSAUR_PROFILE, DINOSAUR_MAP, DINOSAUR_BRING, VEHICLE_DRIVE, VEHICLE_CONVOY -> { }
            case CONVOY_FOLLOW -> convoy(player, facility.convoys().follow(player));
            case CONVOY_STOP -> {
                if (!facility.convoys().stop(player.getUUID())) {
                    player.sendSystemMessage(Component.translatable("message.mantahcorp.convoy.not_driving"));
                }
            }
            case VEHICLE_COME -> vehicle(player, target, facility.chauffeur().call(player, target));
            case VEHICLE_STOP -> player.sendSystemMessage(Component.translatable("message.mantahcorp.vehicle." + (facility.chauffeur().stop(target) ? "stopped" : "not_driving")));
            case DINOSAUR_BRING_ME -> bring(player, target, player.position());
            case DINOSAUR_SEDATE -> answer(player, "sedate", target, facility.errands().sedate(target));
            case DINOSAUR_REMOVE -> {
                DinosaurRecord record = facility.data().dinosaur(target);
                if (record != null) {
                    player.sendSystemMessage(Component.translatable("message.mantahcorp.remove." + (facility.removeDeceased(target) ? "done" : "alive"), record.name()));
                }
            }
            case DINOSAUR_REMOVE_ALL -> {
                int removed = facility.removeDeceased();
                player.sendSystemMessage(Component.translatable("message.mantahcorp.remove." + (removed == 0 ? "none" : "all"), removed));
            }
            case SUPPLY_CALL -> player.sendSystemMessage(Component.translatable("message.mantahcorp.flight." + facility.flights().call(player).name().toLowerCase(Locale.ROOT)));
            case BARRIER_OFF -> player.sendSystemMessage(Component.translatable("message.mantahcorp.barrier." + (facility.fences().disable(target) ? "off" : "gone")));
            case SEA_GATE -> {
                SeaWall gate = facility.data().seaWall(target);
                if (gate == null || !gate.gate()) {
                    player.sendSystemMessage(Component.translatable("message.mantahcorp.buoy.no_gate"));
                } else {
                    facility.buoys().setOpen(target, !gate.open());
                }
            }
            case BARRIER_ALL_OFF -> player.sendSystemMessage(Component.translatable("message.mantahcorp.barrier.all_off", facility.fences().disableAll()));
            case SUPPLY_BRING -> player.sendSystemMessage(Component.translatable("message.mantahcorp.supply." + facility.supplies().request(target).name().toLowerCase(Locale.ROOT), (int) Supplies.FAR));
            case BEHAVIOR_TEST -> behavior(player, target, facility.behavior().test(target), "testing");
            case BEHAVIOR_PLAY -> behavior(player, target, facility.behavior().play(target), "playing");
            case BEHAVIOR_TEACH -> behavior(player, target, facility.behavior().teach(target), "teaching");
            case BEHAVIOR_CALL -> behavior(player, target, facility.behavior().recall(target), "calling");
            case BEHAVIOR_COLLAR -> {
                if (!collar(player, target)) {
                    player.sendSystemMessage(Component.translatable("message.mantahcorp.collar.none", facility.data().dinosaur(target) == null ? "?" : facility.data().dinosaur(target).name()));
                }
            }
            case BEHAVIOR_SUIT -> player.sendSystemMessage(facility.behavior().suit(target, player.getGameProfile().getName())
                    .map(climate -> Component.translatable("message.mantahcorp.behavior.suited", Component.translatable("tablet.mantahcorp.dome.preset_" + climate.name().toLowerCase(Locale.ROOT))))
                    .orElseGet(() -> Component.translatable("message.mantahcorp.behavior.no_dome")));
            case FEEDER_NEXT, FEEDER_PREVIOUS -> player.sendSystemMessage(facility.supplies().changeKeeper(target, action == TabletAction.FEEDER_NEXT));
            case SETTING_NEXT, SETTING_PREVIOUS -> FacilitySettings.Setting.of(target)
                    .ifPresent(s -> facility.change(s, action == TabletAction.SETTING_NEXT, player.getGameProfile().getName()));
            case POWER_TEST -> {
                if (!facility.power().blackout(target, player.getGameProfile().getName())) {
                    player.sendSystemMessage(Component.translatable("message.mantahcorp.power.off"));
                }
            }
            case RESEARCH_START -> Project.of(target).ifPresent(project -> player.sendSystemMessage(Component.translatable("message.mantahcorp.research."
                    + facility.laboratory().start(project, player.getGameProfile().getName()).name().toLowerCase(Locale.ROOT), Component.translatable("tablet.mantahcorp.project." + project.key()))));
            case UPGRADE_BATTERY -> upgrade(player, target, Upgrade.BATTERY);
            case UPGRADE_ARMOR -> upgrade(player, target, Upgrade.ARMOR);
            case UPGRADE_SERVOS -> upgrade(player, target, Upgrade.SERVOS);
            case UPGRADE_SENSORS -> upgrade(player, target, Upgrade.SENSORS);
            case UNIT_SERVICE -> workshop(player, target, "service", facility.workshop().service(target));
            case UPGRADE_CANCEL -> facility.workshop().cancel(target);
            case LOCKDOWN -> facility.requestLockdown(player, !facility.data().lockdown());
            default -> {
                // An order to a robot in storage calls it out first.
                if (!facility.order(target, action.order(), player.getUUID()) && facility.storage().deploy(target)) {
                    facility.order(target, action.order(), player.getUUID());
                }
            }
        }
    }

    private void upgrade(ServerPlayer player, UUID unit, Upgrade upgrade) {
        workshop(player, unit, "ordered", facility.workshop().order(unit, upgrade, player.getGameProfile().getName()));
    }

    private void workshop(ServerPlayer player, UUID unit, String done, Workshop.Answer answer) {
        if (answer != Workshop.Answer.UNKNOWN_UNIT) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.workshop." + (answer == Workshop.Answer.ORDERED ? done : answer.name().toLowerCase(Locale.ROOT)), facility.data().unit(unit).name()));
        }
    }

    /** For people the facility knows, and for those who are here right now. Nobody can lock themselves out. */
    private void access(ServerPlayer player, UUID person, AccessLevel level) {
        PersonnelRecord known = facility.data().person(person);
        ServerPlayer online = facility.server().getPlayerList().getPlayer(person);
        if (person.equals(player.getUUID())) {
            player.sendSystemMessage(Component.translatable("message.mantahcorp.center.own_access"));
        } else if (known != null || online != null) {
            facility.setAccess(person, online != null ? online.getGameProfile().getName() : known.name(), level);
        }
    }

    /** Opens the settings of a collar. False if it has none. */
    public boolean collar(ServerPlayer player, UUID dinosaur) {
        CollarRecord collar = facility.data().collar(dinosaur);
        DinosaurRecord record = facility.data().dinosaur(dinosaur);
        if (collar == null || record == null) {
            return false;
        }
        PacketDistributor.sendToPlayer(player, new TrackingPayloads.ShowCollar(collar, record.name(), (int) Math.min(99999, collar.away(record.lastPosition())), facility.collars().isReturning(dinosaur)));
        return true;
    }

    public void changeCollar(ServerPlayer player, TrackingPayloads.ChangeCollar p) {
        CollarRecord collar = facility.data().collar(p.dinosaur());
        if (collar == null || !facility.accessOf(player).allows(AccessLevel.STAFF)) {
            return;
        }
        switch (p.change()) {
            case SETTINGS -> facility.collars().change(p.dinosaur(), p.radius(), p.on(), null);
            case HOME_HERE -> facility.collars().change(p.dinosaur(), p.radius(), p.on(),
                    new FacilityPos(player.level().dimension().location().toString(), player.getX(), player.getY(), player.getZ()));
            case HOME_AREA -> facility.collars().homeIsItsArea(p.dinosaur());
            case CALL -> facility.collars().callBack(p.dinosaur());
        }
        collar(player, p.dinosaur());
    }

    private void behavior(ServerPlayer player, UUID dinosaur, Behavior.Answer answer, String started) {
        DinosaurRecord record = facility.data().dinosaur(dinosaur);
        player.sendSystemMessage(Component.translatable("message.mantahcorp.behavior." + (answer == Behavior.Answer.STARTED ? started : answer.name().toLowerCase(Locale.ROOT)), record == null ? "?" : record.name()));
    }

    private void vehicle(ServerPlayer player, UUID vehicle, Chauffeur.Answer answer) {
        VehicleRecord record = facility.data().vehicle(vehicle);
        player.sendSystemMessage(Component.translatable("message.mantahcorp.vehicle." + answer.name().toLowerCase(Locale.ROOT), record == null ? "?" : record.name()));
    }

    private void convoy(ServerPlayer player, Convoys.Answer answer) {
        player.sendSystemMessage(Component.translatable("message.mantahcorp.convoy." + answer.name().toLowerCase(Locale.ROOT)));
    }

    /** Has a car, or a whole convoy, drive to a place on the map. */
    public void drive(ServerPlayer player, Optional<UUID> vehicle, int x, int z, int heading, boolean abreast) {
        drive(player, vehicle, x, Optional.empty(), z, heading, abreast);
    }

    /** @param y the height of a floor, for example of a corridor, or empty for the ground */
    public void drive(ServerPlayer player, Optional<UUID> vehicle, int x, Optional<Integer> y, int z, int heading, boolean abreast) {
        if (!facility.accessOf(player).allows(TabletAction.VEHICLE_DRIVE.required())) {
            return;
        }
        // Far away nobody can look for the floor yet. The map knew it, so that has to do.
        Vec3 to = y.map(height -> facility.errands().floor(player.serverLevel(), x, height, z).orElse(new Vec3(x + 0.5, Mth.clamp(height, player.level().getMinBuildHeight(), player.level().getMaxBuildHeight()), z + 0.5)))
                .orElse(new Vec3(x + 0.5, 0, z + 0.5));
        Double floor = y.isPresent() ? to.y : null;
        Float yaw = heading < 0 ? null : (float) (heading % 360);
        vehicle.ifPresentOrElse(id -> vehicle(player, id, facility.chauffeur().drive(player, id, to.x, floor, to.z, yaw)),
                () -> convoy(player, facility.convoys().drive(player, to.x, floor, to.z, yaw, abreast)));
    }

    /** Has a dinosaur brought to a place on the map. */
    public void bring(ServerPlayer player, UUID dinosaur, int x, int z) {
        bring(player, dinosaur, x, Optional.empty(), z);
    }

    public void bring(ServerPlayer player, UUID dinosaur, int x, Optional<Integer> y, int z) {
        if (facility.accessOf(player).allows(TabletAction.DINOSAUR_BRING.required())) {
            y.map(height -> facility.errands().floor(player.serverLevel(), x, height, z)).orElseGet(() -> facility.errands().ground(player.serverLevel(), x, z)).ifPresentOrElse(place -> bring(player, dinosaur, place),
                    () -> answer(player, "bring", dinosaur, Errands.Result.NO_GROUND));
        }
    }

    private void bring(ServerPlayer player, UUID dinosaur, Vec3 to) {
        answer(player, "bring", dinosaur, facility.errands().bring(dinosaur,
                new FacilityPos(player.level().dimension().location().toString(), to.x, to.y, to.z)));
    }

    private void answer(ServerPlayer player, String order, UUID dinosaur, Errands.Result result) {
        DinosaurRecord record = facility.data().dinosaur(dinosaur);
        String key = result == Errands.Result.ORDERED ? order : result.name().toLowerCase(Locale.ROOT);
        player.sendSystemMessage(Component.translatable("message.mantahcorp.errand." + key, record == null ? "?" : record.name()));
    }

    private void medical(ServerPlayer player, UUID dinosaur, String done, String refused, boolean worked) {
        DinosaurRecord record = facility.data().dinosaur(dinosaur);
        player.sendSystemMessage(Component.translatable("message.mantahcorp.medical." + (worked ? done : refused), record == null ? "?" : record.name()));
    }

    private void climate(ServerPlayer player, UUID dome, UnaryOperator<Climate> change) {
        facility.domes().dome(dome).ifPresent(d -> facility.domes().setClimate(dome, change.apply(d.climate()), player.getGameProfile().getName()));
    }

    /** Skips weather that would turn into something else at this temperature. */
    private static Climate nextWeather(Climate climate) {
        DomeWeather[] all = DomeWeather.values();
        int next = climate.sky().ordinal();
        do {
            next = (next + 1) % all.length;
        } while (all[next].at(climate.temperature()) != all[next]);
        return climate.with(all[next]);
    }

    private static AccessLevel next(AccessLevel level) {
        AccessLevel[] all = AccessLevel.values();
        return all[(level.ordinal() + 1) % all.length];
    }

    private void send(ServerPlayer player, Session session, long now) {
        session.sentAt = now;
        session.sentRevision = revision(session.section);
        AccessLevel access = (session.section == TabletSection.SETTINGS || session.section == TabletSection.POWER) && facility.maySet(player) ? AccessLevel.ADMIN : facility.accessOf(player);
        if (session.subject == null) {
            PacketDistributor.sendToPlayer(player, new TabletPayloads.ShowView(
                    TabletViews.build(facility, session.section, access, player.level().dimension().location().toString())));
        } else if (session.section == TabletSection.VEHICLES) {
            PacketDistributor.sendToPlayer(player, new VehiclePayloads.ShowConvoy(facility.convoys().view(player)));
        } else if (session.section == TabletSection.PADDOCKS) {
            PacketDistributor.sendToPlayer(player, new TrackingPayloads.ShowArea(TabletViews.areaProfile(facility, session.subject, access)));
        } else {
            PacketDistributor.sendToPlayer(player, new TrackingPayloads.ShowDinosaur(TabletViews.profile(facility, session.subject, access)));
        }
    }

    private int revision(TabletSection section) {
        int sum = 0;
        for (Topic topic : section.topics()) {
            sum += facility.data().revision(topic);
        }
        return sum;
    }
}
