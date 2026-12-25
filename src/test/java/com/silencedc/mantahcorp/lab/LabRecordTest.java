package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LabRecordTest {
    @Test
    void theFirstSampleOfASpeciesIsWorthMost() {
        LabRecord lab = LabRecord.EMPTY;
        int last = Integer.MAX_VALUE;
        for (int i = 1; i <= LabRecord.ENOUGH + 1; i++) {
            int worth = lab.worth("a");
            assertTrue(worth > 0 && worth <= last);
            int before = lab.points();
            lab = lab.analyzed("a");
            assertEquals(before + worth, lab.points());
            last = worth;
        }
        assertEquals(100, lab.knowledge("a"));
        assertEquals(0, lab.knowledge("b"));
        assertTrue(lab.worth("b") > lab.worth("a"));
    }

    /** Somebody with one dinosaur of each needed species can find out everything sooner or later. */
    @Test
    void everythingCanBeResearched() {
        LabRecord lab = LabRecord.EMPTY;
        int samples = 0;
        while (lab.done().size() < Project.values().length) {
            LabRecord now = lab;
            Optional<Project> next = java.util.Arrays.stream(Project.values()).filter(project -> now.check(project) == LabRecord.Answer.STARTED).findFirst();
            if (next.isPresent()) {
                lab = lab.started(next.get());
                assertEquals(LabRecord.Answer.BUSY, lab.check(java.util.Arrays.stream(Project.values()).filter(p -> !now.done().contains(p)).findFirst().orElseThrow()));
                lab = lab.worked(LabRecord.WORK).finished();
                assertEquals(LabRecord.Answer.KNOWN, lab.check(next.get()));
                assertTrue(lab.points() >= 0);
            } else {
                lab = lab.analyzed("species " + samples++ % 3);
                assertTrue(samples < 200, "stuck: " + lab);
            }
        }
        LabRecord saved = LabRecord.CODEC.parse(JsonOps.INSTANCE, LabRecord.CODEC.encodeStart(JsonOps.INSTANCE, lab).getOrThrow()).getOrThrow();
        assertEquals(lab, saved);
    }

    @Test
    void timesOfOldSamplesAreForgotten() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        LabRecord lab = LabRecord.EMPTY.taken(first, 100, 1000).taken(second, 500, 1000);
        assertEquals(2, lab.taken().size());
        lab = lab.taken(second, 1200, 1000);
        assertFalse(lab.taken().containsKey(first));
        assertEquals(1200L, lab.taken().get(second));
    }

    @Test
    void everyUpgradeHasItsProject() {
        for (Upgrade upgrade : Upgrade.values()) {
            assertEquals(upgrade, Project.of(upgrade).upgrade);
        }
        for (Project project : Project.values()) {
            assertEquals(project, Project.of(project.id()).orElseThrow());
        }
        assertNotEquals(Project.ANALYSIS.id(), Project.BATTERY.id());
    }

    @Test
    void machinesAreRepairedAndUpgraded() {
        MachineRecord machine = MachineRecord.fresh(UUID.randomUUID());
        assertFalse(machine.needsRepair());
        assertFalse(machine.wantingService().needsRepair(), "there is nothing to repair");
        assertTrue(machine.seen(0.9F, 0).wantingService().needsRepair());
        assertFalse(machine.seen(0.9F, 0).needsRepair());
        assertTrue(machine.seen(0.4F, 0).needsRepair() && machine.seen(1, 0.7F).needsRepair());
        assertTrue(machine.seen(0, 1).repairParts() > machine.seen(0.8F, 0).repairParts());
        assertFalse(machine.seen(0.1F, 1).repaired().needsRepair());
        MachineRecord better = machine.ordering(Upgrade.BATTERY).upgraded().ordering(Upgrade.BATTERY).upgraded();
        assertEquals(1, better.upgrades().size());
        assertTrue(better.has(Upgrade.BATTERY) && better.ordered().isEmpty());
        assertEquals(better, MachineRecord.CODEC.parse(JsonOps.INSTANCE, MachineRecord.CODEC.encodeStart(JsonOps.INSTANCE, better).getOrThrow()).getOrThrow());
    }
}
