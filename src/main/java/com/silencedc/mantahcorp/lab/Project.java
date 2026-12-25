package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** Something the laboratory can find out. It costs knowledge from samples, and time. */
public enum Project {
    /** Analyzers work twice as fast. */
    ANALYSIS(15, 1, null, null),
    BATTERY(20, 1, null, Upgrade.BATTERY),
    SENSORS(25, 1, null, Upgrade.SENSORS),
    SERVOS(30, 1, BATTERY, Upgrade.SERVOS),
    ARMOR(30, 2, null, Upgrade.ARMOR),
    /** Charging stations work twice as fast. */
    CHARGING(25, 1, BATTERY, null),
    /** Treatment bays heal twice as fast. */
    MEDICINE(30, 2, null, null),
    /** Dinosaurs sleep twice as long after the gas or the pulse of a robot. */
    SEDATION(30, 3, null, null);

    public static final Codec<Project> CODEC = MoreCodecs.enumByName(Project.class);

    public final int cost;
    /** Of how many species there has to be a sample. */
    public final int species;
    /** What has to be known first. */
    @Nullable
    public final Project after;
    /** What workbenches can build in once it is done. */
    @Nullable
    public final Upgrade upgrade;

    Project(int cost, int species, @Nullable Project after, @Nullable Upgrade upgrade) {
        this.cost = cost;
        this.species = species;
        this.after = after;
        this.upgrade = upgrade;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The tablet selects rows by such a number. */
    public UUID id() {
        return UUID.nameUUIDFromBytes(("mantahcorp:project/" + key()).getBytes(StandardCharsets.UTF_8));
    }

    public static Optional<Project> of(UUID id) {
        for (Project project : values()) {
            if (project.id().equals(id)) {
                return Optional.of(project);
            }
        }
        return Optional.empty();
    }

    public static Project of(Upgrade upgrade) {
        for (Project project : values()) {
            if (project.upgrade == upgrade) {
                return project;
            }
        }
        throw new IllegalStateException("nobody can research " + upgrade);
    }
}
