package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.infrastructure.DeviceRecord;
import com.silencedc.mantahcorp.lab.LabRecord;
import com.silencedc.mantahcorp.lab.LabRecord.Answer;
import com.silencedc.mantahcorp.lab.Project;
import com.silencedc.mantahcorp.lab.Sample;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModItems;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.supply.SupplyBlock;
import com.silencedc.mantahcorp.supply.SupplyBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;

import java.util.UUID;

/**
 * Turns samples into knowledge, and knowledge into projects. Work on a project goes on as long as there is an analyzer
 * with power, also while nobody is near. If a world does not want research, everything is known from the start.
 */
public final class Laboratory {
    private static final int INTERVAL = 20;
    /** A dinosaur gives blood once in a Minecraft day. */
    public static final int REST = 24000;
    private static final int ANALYSIS = 1200;
    /** Open tablets see the progress this often. */
    private static final int SHOW = 200;

    private final Facility facility;
    private final FacilityData data;

    Laboratory(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public LabRecord record() {
        return data.lab();
    }

    public boolean knows(Project project) {
        return !data.settings().lab().research() || data.lab().done().contains(project);
    }

    // --- Samples ---

    public boolean mayTake(UUID dinosaur) {
        long now = facility.now();
        Long last = data.lab().taken().get(dinosaur);
        return last == null || now - last >= REST || now < last;
    }

    public void took(UUID dinosaur) {
        data.setLab(data.lab().taken(dinosaur, facility.now(), REST));
    }

    /** Ticks an analyzer needs for one sample. */
    public int analysisTime() {
        return Math.max(20, (int) (ANALYSIS / (data.settings().lab().speed().factor * (knows(Project.ANALYSIS) ? 2 : 1))));
    }

    /** Returns what it was worth. */
    public int analyzed(Sample sample) {
        int worth = data.lab().worth(sample.species());
        data.setLab(data.lab().analyzed(sample.species()));
        facility.log(Severity.INFO, "sample_analyzed", sample.speciesName(), sample.from(), Integer.toString(worth));
        return worth;
    }

    // --- Projects ---

    public Answer start(Project project, String by) {
        Answer answer = data.settings().lab().research() ? data.lab().check(project) : Answer.KNOWN;
        if (answer == Answer.STARTED) {
            data.setLab(data.lab().started(project));
            facility.log(Severity.INFO, "research_started." + project.key(), by);
        }
        return answer;
    }

    /** Whether anybody works on it: there has to be an analyzer with power. */
    public boolean isWorking() {
        return data.devices(DeviceRecord.Type.ANALYZER).stream().anyMatch(facility.power()::isOn);
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        data.devices(DeviceRecord.Type.ANALYZER).forEach(this::analyze);
        if (data.lab().current().isEmpty() || !data.settings().lab().research() || !isWorking()) {
            return;
        }
        LabRecord worked = data.lab().worked((int) (INTERVAL * data.settings().lab().speed().factor));
        if (worked.progress() >= LabRecord.WORK) {
            Project project = worked.current().orElseThrow();
            data.setLab(worked.finished());
            facility.log(Severity.INFO, "research_done." + project.key());
        } else {
            data.setLab(worked, now % SHOW == 0);
        }
    }

    /** One second of work on the sample in an analyzer. Its lamps show how far it is. */
    private void analyze(DeviceRecord device) {
        ServerLevel level = facility.levelOf(device.dimension());
        if (level == null || !level.isLoaded(device.pos()) || !(level.getBlockEntity(device.pos()) instanceof SupplyBlockEntity box)) {
            return;
        }
        int slot = 0;
        while (slot < box.getContainerSize() && !box.getItem(slot).has(ModItems.SAMPLE.get())) {
            slot++;
        }
        if (slot == box.getContainerSize()) {
            box.work(0, 0);
            return;
        }
        if (!facility.power().isOn(device)) {
            return;
        }
        int work = box.work() + INTERVAL;
        int needed = analysisTime();
        if (work >= needed) {
            analyzed(box.removeItem(slot, 1).get(ModItems.SAMPLE.get()));
            level.playSound(null, device.pos(), ModSounds.SCAN_DONE.get(), SoundSource.BLOCKS, 0.8F, 1);
            work = 0;
        } else if (work % 100 == 0) {
            level.playSound(null, device.pos(), ModSounds.SCAN_TICK.get(), SoundSource.BLOCKS, 0.3F, 0.8F);
        }
        box.work(work, 1 + work * SupplyBlock.FULL / needed);
    }
}
