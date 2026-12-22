package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.control.ControlOrder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.dinosaur.ControlCommand;
import com.silencedc.mantahcorp.dinosaur.DinosaurReading;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * All control chips and their orders. Orders are repeated to loaded dinosaurs twice a second; the
 * moment that stops, for whatever reason, a dinosaur returns to its own will.
 */
public final class MindControl {
    private static final int REPEAT_INTERVAL = 10;
    private static final int NAP = 40;
    private static final int GIVE_UP_AFTER = 600;

    public enum ImplantResult { IMPLANTED, NOT_A_DINOSAUR, AWAKE, ALREADY_CHIPPED }

    private record Progress(FacilityPos destination, double distance, long since) {}

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Progress> journeys = new HashMap<>();

    MindControl(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Collection<ChipRecord> chips() {
        return data.chips();
    }

    public Optional<ChipRecord> chip(UUID dinosaurId) {
        return Optional.ofNullable(data.chip(dinosaurId));
    }

    public boolean isCommanded(UUID dinosaurId) {
        ChipRecord chip = data.chip(dinosaurId);
        return chip != null && chip.commanded();
    }

    // --- Chips ---

    /** Implanting needs a sleeping dinosaur, unless forced. It also registers the dinosaur. */
    public ImplantResult implant(Entity dinosaur, boolean force) {
        if (!facility.gateway().isDinosaur(dinosaur) || facility.gateway().read(dinosaur).carcass()) {
            return ImplantResult.NOT_A_DINOSAUR;
        }
        if (data.chip(dinosaur.getUUID()) != null) {
            return ImplantResult.ALREADY_CHIPPED;
        }
        if (!force && !facility.gateway().read(dinosaur).asleep()) {
            return ImplantResult.AWAKE;
        }
        facility.register(dinosaur, "");
        data.put(ChipRecord.implanted(dinosaur.getUUID()));
        facility.tracking().chipImplanted(dinosaur.getUUID());
        facility.log(Severity.INFO, "chip_implanted", nameOf(dinosaur.getUUID()));
        return ImplantResult.IMPLANTED;
    }

    public boolean remove(UUID dinosaurId) {
        if (data.chip(dinosaurId) == null) {
            return false;
        }
        endOrder(dinosaurId);
        data.removeChip(dinosaurId);
        facility.tracking().chipRemoved(dinosaurId);
        facility.log(Severity.INFO, "chip_removed", nameOf(dinosaurId));
        return true;
    }

    public boolean setActive(UUID dinosaurId, boolean active) {
        ChipRecord chip = data.chip(dinosaurId);
        if (chip == null || chip.active() == active) {
            return false;
        }
        endOrder(dinosaurId);
        data.put(chip.switched(active));
        facility.log(Severity.INFO, active ? "chip_on" : "chip_off", nameOf(dinosaurId));
        return true;
    }

    // --- Orders ---

    /** False if the dinosaur has no active chip. */
    public boolean release(UUID dinosaurId) {
        return give(dinosaurId, chip -> chip.with(ControlOrder.NONE));
    }

    public boolean stay(UUID dinosaurId) {
        return give(dinosaurId, chip -> chip.with(ControlOrder.STAY));
    }

    public boolean sleep(UUID dinosaurId) {
        return give(dinosaurId, chip -> chip.with(ControlOrder.SLEEP));
    }

    public boolean follow(UUID dinosaurId, UUID leader) {
        return give(dinosaurId, chip -> chip.with(ControlOrder.FOLLOW, leader));
    }

    public boolean move(UUID dinosaurId, FacilityPos destination) {
        return give(dinosaurId, chip -> chip.to(destination));
    }

    public boolean attack(UUID dinosaurId, LivingEntity target, String by) {
        if (target.getUUID().equals(dinosaurId) || !give(dinosaurId, chip -> chip.with(ControlOrder.ATTACK, target.getUUID()))) {
            return false;
        }
        facility.log(Severity.WARNING, "control_attack", by, nameOf(dinosaurId), target.getDisplayName().getString());
        return true;
    }

    /** Puts every chipped dinosaur to sleep at once, even those whose chip is switched off. */
    public int emergencyStop(String by) {
        List<ChipRecord> all = List.copyOf(data.chips());
        for (ChipRecord chip : all) {
            journeys.remove(chip.dinosaurId());
            data.put(chip.switched(true).with(ControlOrder.SLEEP));
            facility.takenOver(chip.dinosaurId());
            facility.liveDinosaurs().find(chip.dinosaurId()).ifPresent(dinosaur -> facility.gateway().tranquilize(dinosaur, NAP));
        }
        if (!all.isEmpty()) {
            facility.log(Severity.ALERT, "control_emergency", by, Integer.toString(all.size()));
        }
        return all.size();
    }

    private boolean give(UUID dinosaurId, UnaryOperator<ChipRecord> order) {
        ChipRecord chip = data.chip(dinosaurId);
        if (chip == null || !chip.active()) {
            return false;
        }
        ChipRecord ordered = order.apply(chip);
        if (chip.order() == ControlOrder.SLEEP && ordered.order() == ControlOrder.SLEEP) {
            return true;
        }
        endOrder(dinosaurId);
        data.put(ordered);
        if (ordered.commanded()) {
            // Whoever commands it is responsible for it, so it no longer counts as escaped.
            facility.takenOver(dinosaurId);
            facility.liveDinosaurs().find(dinosaurId).ifPresent(dinosaur -> {
                facility.gateway().wake(dinosaur, false);
                repeat(ordered, dinosaur);
            });
        }
        return true;
    }

    /** Clears up after the current order. The next one may be nothing at all. */
    private void endOrder(UUID dinosaurId) {
        journeys.remove(dinosaurId);
        ChipRecord chip = data.chip(dinosaurId);
        if (chip != null && chip.order() == ControlOrder.SLEEP) {
            facility.liveDinosaurs().find(dinosaurId).ifPresent(dinosaur -> facility.gateway().wake(dinosaur, true));
        }
    }

    // --- Carrying out ---

    void tick(long now) {
        if (now % REPEAT_INTERVAL != 0) {
            return;
        }
        for (ChipRecord chip : List.copyOf(data.chips())) {
            if (chip.commanded()) {
                facility.liveDinosaurs().find(chip.dinosaurId()).ifPresent(dinosaur -> repeat(chip, dinosaur));
            }
        }
    }

    private void repeat(ChipRecord chip, Entity dinosaur) {
        switch (chip.order()) {
            case NONE -> { }
            case STAY -> facility.gateway().control(dinosaur, ControlCommand.HOLD);
            case SLEEP -> facility.gateway().tranquilize(dinosaur, NAP);
            case FOLLOW -> {
                Player leader = chip.subject().map(dinosaur.level()::getPlayerByUUID).orElse(null);
                if (leader == null || leader.isSpectator()) {
                    facility.gateway().control(dinosaur, ControlCommand.HOLD);
                } else {
                    double gap = 3 + dinosaur.getBbWidth() / 2;
                    facility.gateway().control(dinosaur, go(dinosaur, leader.position(), gap, dinosaur.distanceTo(leader) > gap + 8));
                }
            }
            case MOVE -> move(chip, dinosaur);
            case ATTACK -> {
                Entity target = chip.subject().map(((ServerLevel) dinosaur.level())::getEntity).orElse(null);
                if (target instanceof LivingEntity living && living.isAlive() && !isCarcass(living)) {
                    facility.gateway().control(dinosaur, ControlCommand.attack(living));
                } else {
                    finish(chip, dinosaur);
                }
            }
        }
    }

    private void move(ChipRecord chip, Entity dinosaur) {
        FacilityPos goal = chip.destination().orElse(null);
        if (goal == null || !goal.dimension().equals(dinosaur.level().dimension().location().toString())) {
            finish(chip, dinosaur);
            return;
        }
        Vec3 place = new Vec3(goal.x(), goal.y(), goal.z());
        // Jurassic Reborn's path finder is content within one width of the goal along each axis.
        double width = dinosaur.getBbWidth();
        double within = Math.max(1.5 + width / 2, Math.ceil(width) * 1.45);
        double distance = dinosaur.position().distanceTo(place);
        if (distance <= within) {
            finish(chip, dinosaur);
            return;
        }
        long now = facility.now();
        Progress progress = journeys.get(chip.dinosaurId());
        if (progress == null || !progress.destination().equals(goal) || distance < progress.distance() - 1) {
            journeys.put(chip.dinosaurId(), new Progress(goal, distance, now));
        } else if (now - progress.since() > GIVE_UP_AFTER) {
            facility.log(Severity.WARNING, "control_stuck", nameOf(chip.dinosaurId()));
            finish(chip, dinosaur);
            return;
        }
        facility.gateway().control(dinosaur, go(dinosaur, place, within * 0.8, false));
    }

    /** Through the gates of a dome, if one is in the way. */
    private ControlCommand go(Entity dinosaur, Vec3 to, double within, boolean hurry) {
        Vec3 next = facility.routes().lead(dinosaur, to);
        return ControlCommand.go(next, next == to ? within : 1, hurry);
    }

    /** The order is done. It waits for the next one. */
    private void finish(ChipRecord chip, Entity dinosaur) {
        journeys.remove(chip.dinosaurId());
        data.put(chip.with(ControlOrder.STAY));
        facility.gateway().control(dinosaur, ControlCommand.HOLD);
    }

    private boolean isCarcass(Entity entity) {
        if (!facility.gateway().isDinosaur(entity)) {
            return false;
        }
        DinosaurReading reading = facility.gateway().read(entity);
        return reading.carcass();
    }

    private String nameOf(UUID dinosaurId) {
        var record = data.dinosaur(dinosaurId);
        return record == null ? "?" : record.name();
    }
}
