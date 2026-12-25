package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * What the laboratory knows, and what it works on.
 *
 * @param points   knowledge that has not been spent
 * @param progress ticks of work on the current project
 * @param samples  how many of each species were analyzed
 * @param taken    when blood was last taken from a dinosaur, as a game time
 */
public record LabRecord(int points, List<Project> done, Optional<Project> current, int progress, Map<String, Integer> samples, Map<UUID, Long> taken) {
    public static final LabRecord EMPTY = new LabRecord(0, List.of(), Optional.empty(), 0, Map.of(), Map.of());
    /** Ticks of work on one project at normal speed. */
    public static final int WORK = 6000;
    /** So many samples of a species, and there is nothing left to learn from its blood. */
    public static final int ENOUGH = 5;
    private static final int FIRST = 10;
    private static final int MORE = 5;
    private static final int KNOWN = 2;

    public static final Codec<LabRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("points", 0).forGetter(LabRecord::points),
            Project.CODEC.listOf().optionalFieldOf("done", List.of()).forGetter(LabRecord::done),
            Project.CODEC.optionalFieldOf("current").forGetter(LabRecord::current),
            Codec.INT.optionalFieldOf("progress", 0).forGetter(LabRecord::progress),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("samples", Map.of()).forGetter(LabRecord::samples),
            Codec.unboundedMap(MoreCodecs.UUID_STRING, Codec.LONG).optionalFieldOf("taken", Map.of()).forGetter(LabRecord::taken)
    ).apply(i, LabRecord::new));

    public enum Answer { STARTED, KNOWN, BUSY, NEEDS_OTHER, NEEDS_SPECIES, NEEDS_POINTS }

    /** Whether work on a project can start now, and if not, why. */
    public Answer check(Project project) {
        if (done.contains(project)) {
            return Answer.KNOWN;
        }
        if (current.isPresent()) {
            return Answer.BUSY;
        }
        if (project.after != null && !done.contains(project.after)) {
            return Answer.NEEDS_OTHER;
        }
        if (samples.size() < project.species) {
            return Answer.NEEDS_SPECIES;
        }
        return points < project.cost ? Answer.NEEDS_POINTS : Answer.STARTED;
    }

    /** From something else than blood. */
    public LabRecord learned(int more) {
        return new LabRecord(points + more, done, current, progress, samples, taken);
    }

    public LabRecord started(Project project) {
        return new LabRecord(points - project.cost, done, Optional.of(project), 0, samples, taken);
    }

    public LabRecord worked(int ticks) {
        return new LabRecord(points, done, current, progress + ticks, samples, taken);
    }

    public LabRecord finished() {
        List<Project> all = new ArrayList<>(done);
        current.ifPresent(all::add);
        return new LabRecord(points, List.copyOf(all), Optional.empty(), 0, samples, taken);
    }

    /** What one more sample of a species is worth. */
    public int worth(String species) {
        int known = samples.getOrDefault(species, 0);
        return known == 0 ? FIRST : known < ENOUGH ? MORE : KNOWN;
    }

    public LabRecord analyzed(String species) {
        Map<String, Integer> more = new LinkedHashMap<>(samples);
        more.merge(species, 1, Integer::sum);
        return new LabRecord(points + worth(species), done, current, progress, Map.copyOf(more), taken);
    }

    /** In percent. */
    public int knowledge(String species) {
        return Math.min(100, samples.getOrDefault(species, 0) * 100 / ENOUGH);
    }

    /** Remembers when blood was taken, and forgets what is longer ago than it matters. */
    public LabRecord taken(UUID dinosaur, long now, long rest) {
        Map<UUID, Long> times = new HashMap<>(taken);
        times.values().removeIf(time -> now - time >= rest || now < time);
        times.put(dinosaur, now);
        return new LabRecord(points, done, current, progress, samples, Map.copyOf(times));
    }
}
