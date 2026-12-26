package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.behavior.Comfort;
import com.silencedc.mantahcorp.behavior.Comfort.Situation;
import com.silencedc.mantahcorp.behavior.Comfort.Strain;
import com.silencedc.mantahcorp.behavior.Habitat;
import com.silencedc.mantahcorp.behavior.Mood;
import com.silencedc.mantahcorp.behavior.Mood.Level;
import com.silencedc.mantahcorp.behavior.Temperament;
import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.infrastructure.DeviceRecord.Type;
import com.silencedc.mantahcorp.infrastructure.DoorKind;
import com.silencedc.mantahcorp.infrastructure.DoorMode;
import com.silencedc.mantahcorp.infrastructure.DoorRecord;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.medical.Vitals;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.security.Incident;
import com.silencedc.mantahcorp.supply.Ration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * How dinosaurs feel, what they do because of it, and experiments with them.
 *
 * <p>Each registered dinosaur has some stress. It slowly moves toward what its surroundings add up to, see
 * {@link Comfort}. One that is upset walks up and down and calls, and if the settings allow it, tries to break out.
 */
public final class Behavior {
    public enum Answer {
        STARTED, OFF, NOT_LOADED, NO_POST, NO_POWER, NOT_WALKING, BUSY, RESTING, NO_TREAT, TOO_STRESSED, ALREADY_KNOWN, ALREADY_TRAINED, NOT_TRAINED, AT_HOME
    }

    /** What a dinosaur is doing because of its mood, or because of an experiment. */
    private enum Kind { PACE, TEST, PLAY, LESSON, RECALL, OUTBREAK }

    private static final int FEEL_INTERVAL = 100;
    private static final int STEP_INTERVAL = 5;
    private static final int MINUTE = 1200;
    /** Between two experiments with the same dinosaur. */
    public static final int REST = 6000;
    private static final int HEAL_EVERY = 600;
    private static final int WARN_AGAIN = 24000;
    private static final double POST_REACH = 48;
    private static final double CALL_REACH = 160;
    private static final double TREAT_REACH = 24;
    private static final double AFRAID_WITHIN = 20;
    private static final double SHY_WITHIN = 8;
    private static final double FRIENDS_WITHIN = 40;
    private static final int PACE_TIME = 120;
    private static final int TEST_TIME = 240;
    private static final int GIVE_UP = 800;
    private static final int GAMES = 4;
    private static final int GAME_TIME = 140;
    private static final double GAME_RADIUS = 6;
    private static final int RECALL_AT_MOST = 6000;
    private static final int KNOCKS = 3;
    private static final int KNOCK_INTERVAL = 25;
    private static final int RUN_FOR = 200;
    private static final double RUN_OUT = 14;
    private static final float FUN = 25;
    private static final int TEST_POINTS = 10;
    private static final int LESSON_POINTS = 5;
    private static final int GAME_POINTS = 2;

    private static final class Activity {
        final Kind kind;
        final long since;
        final BlockPos post;
        final UUID gate;
        Vec3 to;
        int stage;
        long stageSince;

        Activity(Kind kind, long now, BlockPos post, UUID gate, Vec3 to) {
            this.kind = kind;
            this.since = now;
            this.stageSince = now;
            this.post = post;
            this.gate = gate;
            this.to = to;
        }

        void next(long now) {
            stage++;
            stageSince = now;
        }
    }

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Activity> activities = new HashMap<>();
    private final Map<UUID, List<Strain>> strains = new HashMap<>();
    private final Map<UUID, Long> warned = new HashMap<>();
    private final RandomSource random = RandomSource.create();

    Behavior(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    // --- What people see ---

    public boolean isOn() {
        return data.settings().living().moods();
    }

    public Mood mood(UUID dinosaur) {
        Mood known = data.mood(dinosaur);
        return known == null ? Mood.fresh(dinosaur, facility.now()) : known;
    }

    /** What bothers it. Empty as well if it was not loaded since the server started. */
    public List<Strain> strains(UUID dinosaur) {
        return strains.getOrDefault(dinosaur, List.of());
    }

    /** What it is busy with, as the last part of a translation key. */
    public Optional<String> activity(UUID dinosaur) {
        return Optional.ofNullable(activities.get(dinosaur)).map(activity -> activity.kind.name().toLowerCase(Locale.ROOT));
    }

    /** Walks somewhere because of us, but gates stay shut for it. Only one that comes home may pass. */
    boolean isPacing(UUID dinosaur) {
        Activity activity = activities.get(dinosaur);
        return activity != null && activity.kind != Kind.RECALL;
    }

    void forget(UUID dinosaur) {
        activities.remove(dinosaur);
        strains.remove(dinosaur);
        warned.remove(dinosaur);
    }

    // --- Time goes by ---

    void tick(long now) {
        if (!isOn()) {
            activities.clear();
            return;
        }
        for (DinosaurRecord record : List.copyOf(data.dinosaurs())) {
            if (record.alive() && (now + record.number()) % FEEL_INTERVAL == 0) {
                facility.liveDinosaurs().find(record.id()).ifPresent(entity -> feel(record, entity, now));
            }
        }
        if (now % STEP_INTERVAL == 0) {
            for (Map.Entry<UUID, Activity> entry : List.copyOf(activities.entrySet())) {
                Entity dinosaur = facility.liveDinosaurs().find(entry.getKey()).orElse(null);
                if (dinosaur == null || !(dinosaur.level() instanceof ServerLevel level) || !step(level, dinosaur, entry.getValue(), now)) {
                    activities.remove(entry.getKey(), entry.getValue());
                    data.changed(Topic.BEHAVIOR);
                }
            }
        }
    }

    private void feel(DinosaurRecord record, Entity dinosaur, long now) {
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.carcass()) {
            return;
        }
        Mood mood = mood(record.id());
        List<Strain> found = Comfort.strains(situation(record, dinosaur, reading, mood, now), mood.temperament());
        List<Strain> before = strains.put(record.id(), found);
        Mood after = mood.with(Comfort.toward(mood.stress(), Comfort.target(found)));
        boolean shown = data.mood(record.id()) == null || (int) mood.stress() / 5 != (int) after.stress() / 5 || !found.stream().map(Strain::cause).toList()
                .equals(before == null ? null : before.stream().map(Strain::cause).toList());
        data.put(after, shown);
        if (after.level().ordinal() >= Level.STRESSED.ordinal() && now - warned.getOrDefault(record.id(), -(long) WARN_AGAIN) >= WARN_AGAIN) {
            warned.put(record.id(), now);
            facility.log(Severity.WARNING, "stressed." + (found.isEmpty() ? "upset" : found.getFirst().cause().key()), record.name());
        }
        boolean free = !reading.asleep() && dinosaur.getVehicle() == null && !facility.mindControl().isCommanded(record.id()) && facility.security().incident(record.id()).isEmpty()
                && !facility.feeding().isEating(record.id()) && !activities.containsKey(record.id());
        if (after.stress() < Level.UNEASY.from / 2F && now % HEAL_EVERY < FEEL_INTERVAL && dinosaur instanceof LivingEntity living && living.getHealth() < living.getMaxHealth()) {
            living.heal(1); // Whoever feels well recovers by itself.
        }
        boolean walks = !reading.marine() && !reading.flying();
        if (!free || !walks || after.level().ordinal() < Level.STRESSED.ordinal()) {
            comeBack(record, dinosaur, reading, after, now);
            return;
        }
        double chance = data.settings().living().outbreaks().chance * FEEL_INTERVAL / MINUTE;
        if (after.level() == Level.DISTRESSED && random.nextDouble() < chance && breakOut(record, dinosaur, now)) {
            return;
        }
        if (random.nextInt(5) == 0) {
            pace(record, dinosaur, now);
        }
    }

    private Situation situation(DinosaurRecord record, Entity dinosaur, DinosaurReading reading, Mood mood, long now) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        boolean home = area != null && facility.areas().contains(area, reading.position());
        int temperature;
        int humidity;
        DomeRecord dome = data.domes().stream().filter(d -> d.isIn(dinosaur.level()) && d.stands() && !d.net() && d.contains(dinosaur.position(), 0)).findFirst().orElse(null);
        if (dome != null) {
            temperature = dome.climate().temperature();
            humidity = dome.climate().humidity();
        } else {
            Biome biome = dinosaur.level().getBiome(dinosaur.blockPosition()).value();
            temperature = Comfort.celsius(biome.getBaseTemperature());
            humidity = Math.round(100 * Mth.clamp(biome.getModifiedClimateSettings().downfall(), 0, 1));
        }
        Vitals vitals = facility.gateway().vitals(dinosaur);
        double crowding = 0;
        if (home && !reading.marine() && !reading.flying()) {
            double needed = facility.areas().residents(area.id()).stream().mapToDouble(r -> facility.liveDinosaurs().find(r.id()).map(e -> Comfort.room(e.getBbWidth())).orElse(0.0)).sum();
            crowding = needed / ((area.maxX() - area.minX() + 1.0) * (area.maxZ() - area.minZ() + 1.0));
        }
        int friends = 0;
        boolean threatened = false;
        Set<Ration> diet = facility.supplies().diet(dinosaur);
        for (Entity other : facility.liveDinosaurs().all()) {
            double away = other == dinosaur || other.level() != dinosaur.level() ? Double.MAX_VALUE : other.distanceTo(dinosaur);
            if (away > FRIENDS_WITHIN || facility.gateway().read(other).carcass()) {
                continue;
            }
            if (other.getType() == dinosaur.getType()) {
                friends++;
            } else if (away < AFRAID_WITHIN && !diet.contains(Ration.MEAT) && facility.supplies().diet(other).contains(Ration.MEAT)
                    && other.getBbWidth() > dinosaur.getBbWidth() * 0.6 && !facility.gateway().read(other).asleep()) {
                threatened = true;
            }
        }
        boolean visitors = mood.temperament() == Temperament.SHY && dinosaur.level().players().stream().anyMatch(player -> !player.isSpectator() && player.distanceTo(dinosaur) < SHY_WITHIN);
        boolean upset = facility.security().incident(record.id()).isPresent() || facility.mindControl().isCommanded(record.id());
        return new Situation(reading.marine() ? null : Habitat.of(reading.speciesId()), temperature, humidity, vitals.energy(), vitals.water(),
                reading.maxHealth() <= 0 ? 1 : reading.health() / reading.maxHealth(), crowding, facility.gateway().company(dinosaur), friends, threatened, visitors, upset,
                (now - mood.played()) / 24000.0);
    }

    // --- What it does because of that ---

    private void pace(DinosaurRecord record, Entity dinosaur, long now) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        if (area == null || !facility.areas().contains(area, record.lastPosition()) || !(dinosaur.level() instanceof ServerLevel level)) {
            return;
        }
        for (int i = 0; i < 6; i++) {
            Vec3 place = spot(level, area, dinosaur.position().add(random.nextInt(25) - 12, 0, random.nextInt(25) - 12), dinosaur.getBbWidth() / 2 + 2);
            if (place != null && Math.abs(place.y - dinosaur.getY()) < 3) {
                facility.gateway().call(dinosaur);
                particles(level, dinosaur, ParticleTypes.ANGRY_VILLAGER, 3);
                activities.put(dinosaur.getUUID(), new Activity(Kind.PACE, now, null, null, place));
                return;
            }
        }
    }

    /** Ground inside of an area, not right at its wall. */
    private Vec3 spot(ServerLevel level, ContainmentArea area, Vec3 near, double margin) {
        double x = near.x;
        double z = near.z;
        if (x < area.minX() + margin || x > area.maxX() + 1 - margin || z < area.minZ() + margin || z > area.maxZ() + 1 - margin) {
            return null;
        }
        Vec3 ground = facility.errands().ground(level, Mth.floor(x), Mth.floor(z)).orElse(null);
        return ground != null && level.getFluidState(BlockPos.containing(ground)).isEmpty()
                && facility.areas().contains(area, new FacilityPos(area.dimension(), ground.x, ground.y, ground.z)) ? ground : null;
    }

    private boolean breakOut(DinosaurRecord record, Entity dinosaur, long now) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        if (area == null || !facility.areas().contains(area, record.lastPosition())) {
            return false;
        }
        // A dome keeps its own list.
        Stream<UUID> doors = Stream.concat(area.doors().stream(), facility.areas().domeOf(area.id()).stream().flatMap(dome -> dome.doors().stream()));
        DoorRecord gate = doors.map(data::door).filter(door -> door != null && door.kind() == DoorKind.GATE && door.area().isIn(dinosaur.level()))
                .min(Comparator.comparingDouble(door -> door.area().box().distanceToSqr(dinosaur.position()))).orElse(null);
        if (gate == null) {
            return false;
        }
        activities.put(record.id(), new Activity(Kind.OUTBREAK, now, null, gate.id(), before(gate, dinosaur.position(), dinosaur.getBbWidth() / 2 + 1.5)));
        data.changed(Topic.BEHAVIOR);
        return true;
    }

    /** In front of a gate, on the side where somebody is. */
    private static Vec3 before(DoorRecord gate, Vec3 from, double away) {
        Vec3 middle = gate.area().box().getCenter();
        double floor = gate.area().box().minY;
        if (gate.area().sizeX() >= gate.area().sizeZ()) {
            return new Vec3(middle.x, floor, middle.z + (from.z < middle.z ? -away : away));
        }
        return new Vec3(middle.x + (from.x < middle.x ? -away : away), floor, middle.z);
    }

    /** One that was trained comes back when its post calls. People can ask for it, and in an escape it happens at once. */
    private void comeBack(DinosaurRecord record, Entity dinosaur, DinosaurReading reading, Mood mood, long now) {
        Incident incident = facility.security().incident(record.id()).orElse(null);
        if (incident != null && !incident.ordered() && incident.care().isEmpty() && mood.isTrained() && !activities.containsKey(record.id()) && !facility.mindControl().isCommanded(record.id())) {
            recall(record, dinosaur, reading, now);
        }
    }

    // --- Experiments ---

    /** A sound nobody expects. What the dinosaur does then shows its character. */
    public Answer test(UUID id) {
        return begin(id, Kind.TEST);
    }

    /** Light and sound to run after. It relaxes, and is not bored any more. */
    public Answer play(UUID id) {
        return begin(id, Kind.PLAY);
    }

    /** Comes to the post when it calls, and gets something for it. */
    public Answer teach(UUID id) {
        return begin(id, Kind.LESSON);
    }

    private Answer begin(UUID id, Kind kind) {
        if (!isOn()) {
            return Answer.OFF;
        }
        DinosaurRecord record = data.dinosaur(id);
        Entity dinosaur = record == null || !record.alive() ? null : facility.liveDinosaurs().find(id).orElse(null);
        if (dinosaur == null || !(dinosaur.level() instanceof ServerLevel level)) {
            return Answer.NOT_LOADED;
        }
        Mood mood = mood(id);
        if (kind == Kind.TEST && mood.studied()) {
            return Answer.ALREADY_KNOWN;
        }
        if (kind == Kind.LESSON && mood.isTrained()) {
            return Answer.ALREADY_TRAINED;
        }
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (reading.marine() || reading.flying()) {
            return Answer.NOT_WALKING;
        }
        List<DeviceRecord> posts = posts(record, dinosaur, POST_REACH);
        if (posts.isEmpty()) {
            return Answer.NO_POST;
        }
        DeviceRecord post = posts.stream().filter(facility.power()::isOn).findFirst().orElse(null);
        if (post == null) {
            return Answer.NO_POWER;
        }
        if (reading.asleep() || dinosaur.getVehicle() != null || facility.mindControl().isCommanded(id) || facility.security().incident(id).isPresent()
                || activities.containsKey(id) && activities.get(id).kind != Kind.PACE) {
            return Answer.BUSY;
        }
        long now = facility.now();
        if (now - mood.session() < REST && now >= mood.session()) {
            return Answer.RESTING;
        }
        if (kind != Kind.PLAY && mood.level() == Level.DISTRESSED) {
            return Answer.TOO_STRESSED;
        }
        if (kind == Kind.LESSON && treats(post, dinosaur).isEmpty()) {
            return Answer.NO_TREAT;
        }
        Activity activity = new Activity(kind, now, post.pos(), null, null);
        activity.to = switch (kind) {
            case PLAY -> game(level, record, post.pos(), 0);
            case TEST -> reaction(level, record, dinosaur, post.pos(), mood.temperament());
            default -> Vec3.atBottomCenterOf(post.pos());
        };
        activities.put(id, activity);
        sound(level, post.pos(), kind == Kind.PLAY ? ModSounds.POST_PLAY.get() : ModSounds.POST_CALL.get());
        facility.log(Severity.INFO, "experiment_" + kind.name().toLowerCase(Locale.ROOT), record.name());
        data.changed(Topic.BEHAVIOR);
        return Answer.STARTED;
    }

    /** Has one that was trained come home. */
    public Answer recall(UUID id) {
        if (!isOn()) {
            return Answer.OFF;
        }
        DinosaurRecord record = data.dinosaur(id);
        Entity dinosaur = record == null || !record.alive() ? null : facility.liveDinosaurs().find(id).orElse(null);
        if (dinosaur == null) {
            return Answer.NOT_LOADED;
        }
        if (!mood(id).isTrained()) {
            return Answer.NOT_TRAINED;
        }
        return recall(record, dinosaur, facility.gateway().read(dinosaur), facility.now());
    }

    private Answer recall(DinosaurRecord record, Entity dinosaur, DinosaurReading reading, long now) {
        if (reading.marine() || reading.flying()) {
            return Answer.NOT_WALKING;
        }
        if (reading.asleep() || dinosaur.getVehicle() != null) {
            return Answer.BUSY;
        }
        if (facility.isAtHome(record.id(), dinosaur.position())) {
            return Answer.AT_HOME;
        }
        List<DeviceRecord> posts = posts(record, dinosaur, CALL_REACH);
        DeviceRecord post = posts.stream().filter(facility.power()::isOn).findFirst().orElse(null);
        if (post == null) {
            return posts.isEmpty() ? Answer.NO_POST : Answer.NO_POWER;
        }
        if (facility.homeOf(record.id()).isEmpty()) {
            return Answer.NOT_LOADED;
        }
        activities.put(record.id(), new Activity(Kind.RECALL, now, post.pos(), null, null));
        sound((ServerLevel) dinosaur.level(), post.pos(), ModSounds.POST_CALL.get());
        facility.log(Severity.INFO, "recalled", record.name());
        data.changed(Topic.BEHAVIOR);
        return Answer.STARTED;
    }

    /** In its area, or close by if it has none. The nearest first. */
    private List<DeviceRecord> posts(DinosaurRecord record, Entity dinosaur, double reach) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        return data.devices(Type.POST).stream().filter(post -> post.isIn(dinosaur.level()) && post.pos().closerToCenterThan(dinosaur.position(), reach)
                        && (area == null || facility.areas().contains(area, new FacilityPos(post.dimension(), post.pos().getX() + 0.5, post.pos().getY(), post.pos().getZ() + 0.5))))
                .sorted(Comparator.comparingDouble(post -> post.pos().distToCenterSqr(dinosaur.position()))).toList();
    }

    /** Boxes near a post with something in them that it eats. */
    private Optional<Container> treats(DeviceRecord post, Entity dinosaur) {
        return data.devices().stream().filter(device -> (device.type() == Type.FEEDER || device.type() == Type.DEPOT) && device.dimension().equals(post.dimension())
                        && device.pos().closerThan(post.pos(), TREAT_REACH))
                .map(facility.supplies()::box).flatMap(Optional::stream)
                .filter(box -> facility.supplies().diet(dinosaur).stream().anyMatch(ration -> box.countItem(ration.item()) > 0)).findFirst();
    }

    private Vec3 game(ServerLevel level, DinosaurRecord record, BlockPos post, int number) {
        ContainmentArea area = facility.areaOf(record).orElse(null);
        double start = random.nextDouble() * Mth.TWO_PI;
        for (int i = 0; i < 8; i++) {
            double angle = start + i * Mth.TWO_PI / 8;
            Vec3 near = post.getBottomCenter().add(Math.cos(angle) * GAME_RADIUS, 0, Math.sin(angle) * GAME_RADIUS);
            Vec3 place = area == null ? facility.errands().ground(level, Mth.floor(near.x), Mth.floor(near.z)).orElse(null) : spot(level, area, near, 2);
            if (place != null && Math.abs(place.y - post.getY()) < 2) {
                return place;
            }
        }
        return Vec3.atBottomCenterOf(post);
    }

    /** Where it goes after the sound. */
    private Vec3 reaction(ServerLevel level, DinosaurRecord record, Entity dinosaur, BlockPos post, Temperament temperament) {
        Vec3 there = Vec3.atBottomCenterOf(post);
        return switch (temperament) {
            case CURIOUS, BOLD -> there;
            case EASYGOING -> dinosaur.position();
            case SHY -> {
                ContainmentArea area = facility.areaOf(record).orElse(null);
                Vec3 best = dinosaur.position();
                for (int i = 0; i < 16; i++) {
                    Vec3 near = dinosaur.position().add(random.nextInt(29) - 14, 0, random.nextInt(29) - 14);
                    Vec3 place = area == null ? facility.errands().ground(level, Mth.floor(near.x), Mth.floor(near.z)).orElse(null) : spot(level, area, near, dinosaur.getBbWidth() / 2 + 2);
                    if (place != null && Math.abs(place.y - dinosaur.getY()) < 3 && place.distanceTo(there) > best.distanceTo(there)) {
                        best = place;
                    }
                }
                yield best;
            }
        };
    }

    // --- Step by step ---

    /** False once it is over. */
    private boolean step(ServerLevel level, Entity dinosaur, Activity activity, long now) {
        DinosaurRecord record = data.dinosaur(dinosaur.getUUID());
        DinosaurReading reading = facility.gateway().read(dinosaur);
        if (record == null || reading.carcass() || reading.asleep() || dinosaur.getVehicle() != null || facility.mindControl().isCommanded(record.id())) {
            return false;
        }
        boolean incident = facility.security().incident(record.id()).isPresent();
        if (incident && activity.kind != Kind.RECALL && !(activity.kind == Kind.OUTBREAK && activity.stage == 2) || activity.post != null && facility.devices().at(level, activity.post).isEmpty()) {
            return false;
        }
        long age = now - activity.since;
        return switch (activity.kind) {
            case PACE -> age < PACE_TIME && !isAt(dinosaur, activity.to, 1.5) && drive(dinosaur, activity.to);
            case TEST -> test(level, record, dinosaur, activity, age, now);
            case PLAY -> play(level, record, dinosaur, activity, now);
            case LESSON -> lesson(level, record, dinosaur, activity, age, now);
            case RECALL -> comeHome(record, dinosaur, activity, age);
            case OUTBREAK -> breakThrough(level, record, dinosaur, activity, now);
        };
    }

    private boolean drive(Entity dinosaur, Vec3 to) {
        return facility.gateway().drive(dinosaur, to);
    }

    private static boolean isAt(Entity dinosaur, Vec3 place, double within) {
        Vec3 off = place.subtract(dinosaur.position());
        return off.horizontalDistance() < within + dinosaur.getBbWidth() / 2 && Math.abs(off.y) < 3;
    }

    private boolean test(ServerLevel level, DinosaurRecord record, Entity dinosaur, Activity activity, long age, long now) {
        Temperament temperament = mood(record.id()).temperament();
        boolean there = isAt(dinosaur, activity.to, temperament == Temperament.BOLD ? 4 : 2);
        drive(dinosaur, there ? dinosaur.position() : activity.to);
        if (there && activity.stage == 0) {
            activity.next(now);
            if (temperament == Temperament.BOLD) {
                facility.gateway().call(dinosaur);
            }
        }
        if (age < TEST_TIME || activity.stage == 0 && age < GIVE_UP) {
            return true;
        }
        particles(level, dinosaur, ParticleTypes.HAPPY_VILLAGER, 12);
        data.put(mood(record.id()).tested(now), true);
        learn(TEST_POINTS);
        facility.log(Severity.INFO, "character." + temperament.key(), record.name(), Integer.toString(TEST_POINTS));
        sound(level, activity.post, ModSounds.SCAN_DONE.get());
        return false;
    }

    private boolean play(ServerLevel level, DinosaurRecord record, Entity dinosaur, Activity activity, long now) {
        level.sendParticles(ParticleTypes.END_ROD, activity.to.x, activity.to.y + 0.6, activity.to.z, 3, 0.25, 0.3, 0.25, 0.02);
        drive(dinosaur, activity.to);
        if (!isAt(dinosaur, activity.to, 2) && now - activity.stageSince < GAME_TIME) {
            return true;
        }
        particles(level, dinosaur, ParticleTypes.NOTE, 5);
        activity.next(now);
        if (activity.stage < GAMES) {
            activity.to = game(level, record, activity.post, activity.stage);
            sound(level, activity.post, ModSounds.POST_PLAY.get());
            return true;
        }
        Mood mood = mood(record.id());
        data.put(mood.played(now).with(mood.stress() - FUN), true);
        learn(GAME_POINTS);
        particles(level, dinosaur, ParticleTypes.HEART, 6);
        facility.log(Severity.INFO, "played", record.name());
        return false;
    }

    private boolean lesson(ServerLevel level, DinosaurRecord record, Entity dinosaur, Activity activity, long age, long now) {
        if (!isAt(dinosaur, activity.to, 2)) {
            drive(dinosaur, activity.to);
            if (age > 0 && age % 200 == 0) {
                sound(level, activity.post, ModSounds.POST_CALL.get());
            }
            if (age >= GIVE_UP) {
                facility.log(Severity.INFO, "lesson_failed", record.name());
                return false;
            }
            return true;
        }
        drive(dinosaur, dinosaur.position());
        if (activity.stage == 0) {
            activity.next(now);
        }
        if (now - activity.stageSince < 40) {
            return true;
        }
        DeviceRecord post = facility.devices().at(level, activity.post).orElseThrow();
        Container box = treats(post, dinosaur).orElse(null);
        if (box == null) {
            facility.log(Severity.INFO, "lesson_failed", record.name()); // Somebody else ate it.
            return false;
        }
        Ration ration = facility.supplies().diet(dinosaur).stream().filter(r -> box.countItem(r.item()) > 0).findFirst().orElseThrow();
        for (int slot = 0; slot < box.getContainerSize(); slot++) {
            if (box.getItem(slot).is(ration.item())) {
                box.removeItem(slot, 1);
                break;
            }
        }
        box.setChanged();
        facility.supplies().changed();
        facility.gateway().feed(dinosaur, Math.min(95, facility.gateway().vitals(dinosaur).energy() + 10));
        level.playSound(null, dinosaur.blockPosition(), ModSounds.EAT.get(), SoundSource.NEUTRAL, 1, dinosaur.getBbWidth() > 2 ? 0.7F : 1);
        particles(level, dinosaur, ParticleTypes.HAPPY_VILLAGER, 12);
        Mood taught = mood(record.id()).taught(now);
        data.put(taught, true);
        learn(LESSON_POINTS);
        facility.log(Severity.INFO, taught.isTrained() ? "trained" : "lesson_done", record.name(), taught.lessons() + "/" + Mood.TRAINED);
        return false;
    }

    private boolean comeHome(DinosaurRecord record, Entity dinosaur, Activity activity, long age) {
        Vec3 home = facility.homeOf(record.id()).orElse(null);
        if (home == null || age > RECALL_AT_MOST || !facility.guide().canLead(dinosaur, home)) {
            return false;
        }
        if (facility.isAtHome(record.id(), dinosaur.position()) && facility.security().incident(record.id()).isEmpty()) {
            return false;
        }
        if (age % 400 == 0 && age > 0) {
            sound((ServerLevel) dinosaur.level(), activity.post, ModSounds.POST_CALL.get());
        }
        drive(dinosaur, facility.guide().lead(dinosaur, home));
        return true;
    }

    /** To the gate, against it, and out. A gate that somebody locked holds. */
    private boolean breakThrough(ServerLevel level, DinosaurRecord record, Entity dinosaur, Activity activity, long now) {
        DoorRecord gate = data.door(activity.gate);
        if (gate == null) {
            return false;
        }
        long age = now - activity.stageSince;
        switch (activity.stage) {
            case 0 -> {
                drive(dinosaur, activity.to);
                if (!isAt(dinosaur, activity.to, 1.5)) {
                    return age < GIVE_UP;
                }
                activity.next(now);
                facility.gateway().call(dinosaur);
            }
            case 1 -> {
                drive(dinosaur, dinosaur.position());
                if (age > 0 && age % KNOCK_INTERVAL == 0) {
                    Vec3 middle = gate.area().box().getCenter();
                    level.playSound(null, middle.x, middle.y, middle.z, ModSounds.GATE_BANG.get(), SoundSource.BLOCKS, 2, dinosaur.getBbWidth() > 2 ? 0.8F : 1.1F);
                    level.sendParticles(ParticleTypes.CRIT, middle.x, middle.y, middle.z, 20, gate.area().sizeX() / 4.0, 0.8, gate.area().sizeZ() / 4.0, 0.2);
                }
                if (age < KNOCKS * KNOCK_INTERVAL + 5) {
                    return true;
                }
                if (gate.mode() == DoorMode.LOCKED || facility.doors().isRestricted(gate)) {
                    facility.log(Severity.WARNING, "gate_held", record.name(), gate.name());
                    return false;
                }
                facility.doors().force(gate.id());
                facility.log(Severity.ALERT, "outbreak", record.name(), gate.name());
                activity.to = before(gate, gate.area().box().getCenter().scale(2).subtract(dinosaur.position()), RUN_OUT);
                activity.next(now);
            }
            default -> {
                drive(dinosaur, activity.to);
                return age < RUN_FOR && !isAt(dinosaur, activity.to, 2);
            }
        }
        return true;
    }

    /** Forgets that it just took part in an experiment. For tests, which cannot wait. */
    public void rest(UUID id) {
        Mood mood = mood(id);
        data.put(new Mood(id, mood.stress(), mood.studied(), mood.lessons(), Long.MIN_VALUE / 2, mood.played()), true);
    }

    /** Puts a dinosaur in the worst mood and has it try at once. For tests and for operators who want to see it. */
    public boolean provoke(UUID id) {
        DinosaurRecord record = data.dinosaur(id);
        Entity dinosaur = record == null ? null : facility.liveDinosaurs().find(id).orElse(null);
        if (dinosaur == null) {
            return false;
        }
        data.put(mood(id).with(100), true);
        return breakOut(record, dinosaur, facility.now());
    }

    // --- Domes ---

    /** Gives the dome of a dinosaur the climate in which those who live there feel best together. Empty if it lives in none. */
    public Optional<ClimatePreset> suit(UUID id, String by) {
        DinosaurRecord record = data.dinosaur(id);
        ContainmentArea area = record == null ? null : facility.areaOf(record).orElse(null);
        DomeRecord dome = area == null ? null : facility.areas().domeOf(area.id()).filter(d -> !d.net()).orElse(null);
        if (dome == null) {
            return Optional.empty();
        }
        List<ClimatePreset> wanted = facility.areas().residents(area.id()).stream().filter(r -> !isMarine(r)).map(r -> Habitat.of(r.speciesId())).toList();
        ClimatePreset best = Comfort.best(wanted, dome.climate().preset());
        facility.domes().setClimate(dome.id(), dome.climate().with(best), by);
        return Optional.of(best);
    }

    public boolean isMarine(DinosaurRecord record) {
        return facility.liveDinosaurs().find(record.id()).filter(entity -> facility.gateway().read(entity).marine()).isPresent();
    }

    // --- Small things ---

    private void learn(int points) {
        data.setLab(data.lab().learned(points));
    }

    private static void sound(ServerLevel level, BlockPos post, SoundEvent sound) {
        level.playSound(null, post, sound, SoundSource.BLOCKS, 2, 1);
        level.sendParticles(ParticleTypes.NOTE, post.getX() + 0.5, post.getY() + 1.3, post.getZ() + 0.5, 4, 0.3, 0.2, 0.3, 1);
    }

    private static void particles(ServerLevel level, Entity dinosaur, ParticleOptions kind, int count) {
        double wide = dinosaur.getBbWidth() / 2;
        level.sendParticles(kind, dinosaur.getX(), dinosaur.getY() + dinosaur.getBbHeight(), dinosaur.getZ(), count, wide, 0.3, wide, 0.05);
    }
}
