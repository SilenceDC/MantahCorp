package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.lab.MachineRecord;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Upgrade;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.robot.SecurityRobot;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Repairs and upgrades robots. They come to a workbench by themselves when they are damaged, worn, or when somebody ordered it. */
public final class Workshop {
    /** The upgrade is empty for a repair. */
    public record Job(BlockPos bench, Optional<Upgrade> upgrade, int parts) {}

    public enum Answer { ORDERED, NOT_RESEARCHED, INSTALLED, NO_BENCH, UNKNOWN_UNIT }

    private final Facility facility;
    private final FacilityData data;
    /** One robot at a time at each bench. */
    private final Map<UUID, BlockPos> claims = new HashMap<>();

    Workshop(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public MachineRecord machine(UUID unit) {
        MachineRecord known = data.machine(unit);
        return known == null ? MachineRecord.fresh(unit) : known;
    }

    /** A robot reports how it is. Small changes are not worth writing down. */
    public void observe(SecurityRobot robot) {
        MachineRecord known = machine(robot.unitId());
        float health = robot.getHealth() / robot.getMaxHealth();
        if (Math.abs(known.health() - health) > 0.02F || Math.abs(known.wear() - robot.wear()) > 0.02F || health == 1 && known.health() < 1) {
            data.put(known.seen(health, robot.wear()));
        }
    }

    // --- Orders ---

    public Answer order(UUID unit, Upgrade upgrade, String by) {
        if (data.unit(unit) == null) {
            return Answer.UNKNOWN_UNIT;
        }
        MachineRecord machine = machine(unit);
        if (machine.has(upgrade)) {
            return Answer.INSTALLED;
        }
        if (!facility.laboratory().knows(Project.of(upgrade))) {
            return Answer.NOT_RESEARCHED;
        }
        if (data.devices(DeviceRecord.Type.WORKBENCH).isEmpty()) {
            return Answer.NO_BENCH;
        }
        data.put(machine.ordering(upgrade));
        facility.log(Severity.INFO, "upgrade_ordered." + upgrade.key(), by, data.unit(unit).name());
        return Answer.ORDERED;
    }

    public Answer service(UUID unit) {
        if (data.unit(unit) == null) {
            return Answer.UNKNOWN_UNIT;
        }
        if (data.devices(DeviceRecord.Type.WORKBENCH).isEmpty()) {
            return Answer.NO_BENCH;
        }
        data.put(machine(unit).wantingService());
        return Answer.ORDERED;
    }

    public void cancel(UUID unit) {
        if (data.machine(unit) != null) {
            data.put(data.machine(unit).withoutOrder());
        }
    }

    // --- Work ---

    /** What a robot should have done to it now. Empty if nothing, or if no bench is free that has the parts. */
    public Optional<Job> next(SecurityRobot robot) {
        MachineRecord machine = machine(robot.unitId());
        boolean repair = machine.needsRepair();
        if (!repair && machine.ordered().isEmpty()) {
            return Optional.empty();
        }
        Optional<Upgrade> upgrade = repair ? Optional.empty() : machine.ordered();
        int parts = upgrade.map(u -> u.parts).orElse(machine.repairParts());
        claims.remove(robot.unitId());
        claims.keySet().removeIf(id -> data.unit(id) == null);
        return data.devices(DeviceRecord.Type.WORKBENCH).stream()
                .filter(bench -> bench.isIn(robot.level()) && !claims.containsValue(bench.pos()) && facility.power().isOn(bench))
                // One that is not loaded may well have them.
                .filter(bench -> facility.supplies().box(bench).map(box -> box.countItem(ModItems.REPAIR_PARTS.get()) >= parts).orElse(true))
                .min(Comparator.comparingDouble(bench -> bench.pos().distSqr(robot.blockPosition())))
                .map(bench -> {
                    claims.put(robot.unitId(), bench.pos());
                    return new Job(bench.pos(), upgrade, parts);
                });
    }

    public void release(UUID unit) {
        claims.remove(unit);
    }

    /** The work is done. False if somebody took the parts away in the meantime. */
    public boolean finish(SecurityRobot robot, Job job) {
        Container box = robot.level().getBlockEntity(job.bench()) instanceof Container container ? container : null;
        if (box == null || box.countItem(ModItems.REPAIR_PARTS.get()) < job.parts()) {
            return false;
        }
        SupplyBlockEntity.take(box, ModItems.REPAIR_PARTS.get(), job.parts());
        facility.supplies().changed();
        MachineRecord machine = machine(robot.unitId());
        if (job.upgrade().isPresent()) {
            data.put(machine.upgraded());
            robot.refit(machine(robot.unitId()));
            facility.log(Severity.INFO, "upgraded." + job.upgrade().get().key(), facility.nameOf(robot));
        } else {
            data.put(machine.repaired());
            robot.repair();
            facility.log(Severity.INFO, "repaired", facility.nameOf(robot), Integer.toString(job.parts()));
        }
        return true;
    }
}
