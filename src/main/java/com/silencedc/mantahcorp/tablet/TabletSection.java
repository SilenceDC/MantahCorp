package com.silencedc.mantahcorp.tablet;

import com.silencedc.mantahcorp.facility.Topic;

import java.util.Locale;
import java.util.Set;

/**
 * Tablet pages, in navigation order. A page is added in the phase that gives it real content, so the
 * tablet never shows an empty promise. Topics decide when an open page is refreshed.
 */
public enum TabletSection {
    DASHBOARD(Topic.MEDICAL, Topic.DINOSAURS, Topic.UNITS, Topic.INCIDENTS, Topic.AREAS, Topic.LOG, Topic.SETTINGS),
    DINOSAURS(Topic.BEHAVIOR, Topic.MEDICAL, Topic.DINOSAURS, Topic.INCIDENTS, Topic.AREAS, Topic.CONTROL, Topic.SETTINGS),
    MAP(Topic.DINOSAURS, Topic.UNITS, Topic.INCIDENTS, Topic.AREAS, Topic.SETTINGS),
    /** How dinosaurs feel, and experiments. */
    BEHAVIOR(Topic.BEHAVIOR, Topic.DINOSAURS, Topic.DOMES, Topic.SETTINGS),
    CONTROL(Topic.CONTROL, Topic.DINOSAURS, Topic.SETTINGS),
    UNITS(Topic.UNITS, Topic.SETTINGS),
    /** Walls of drones, and drones around a dinosaur. */
    BARRIERS(Topic.INFRASTRUCTURE, Topic.UNITS, Topic.INCIDENTS, Topic.DINOSAURS, Topic.SETTINGS),
    /** Cars and snow machines. */
    VEHICLES(Topic.VEHICLES, Topic.UNITS, Topic.SETTINGS),
    INFRASTRUCTURE(Topic.INFRASTRUCTURE, Topic.SETTINGS),
    DOMES(Topic.DOMES, Topic.SETTINGS),
    ALERTS(Topic.INCIDENTS, Topic.DINOSAURS, Topic.MEDICAL, Topic.SETTINGS),
    MEDICAL(Topic.MEDICAL, Topic.DINOSAURS, Topic.INCIDENTS, Topic.AREAS, Topic.INFRASTRUCTURE, Topic.SETTINGS),
    PADDOCKS(Topic.MEDICAL, Topic.AREAS, Topic.UNITS, Topic.DINOSAURS, Topic.INCIDENTS, Topic.INFRASTRUCTURE, Topic.SETTINGS),
    /** Depots, stations and the supply plane. */
    SUPPLY(Topic.SUPPLY, Topic.INFRASTRUCTURE, Topic.SETTINGS),
    POWER(Topic.POWER, Topic.SETTINGS),
    /** Projects and species. */
    RESEARCH(Topic.LAB, Topic.INFRASTRUCTURE, Topic.ARCHIVE, Topic.DINOSAURS, Topic.SETTINGS),
    /** Repairs and upgrades of the robots. */
    WORKSHOP(Topic.LAB, Topic.UNITS, Topic.SUPPLY, Topic.INFRASTRUCTURE, Topic.SETTINGS),
    /** Finished incidents, the service of the robots, and what adds up. */
    RECORDS(Topic.ARCHIVE, Topic.UNITS, Topic.DINOSAURS, Topic.INCIDENTS, Topic.CAMERAS, Topic.SETTINGS),
    PERSONNEL(Topic.SETTINGS),
    ACTIVITY(Topic.LOG, Topic.SETTINGS),
    SETTINGS(Topic.SETTINGS);

    private final Set<Topic> topics;

    TabletSection(Topic... topics) {
        this.topics = Set.of(topics);
    }

    public Set<Topic> topics() {
        return topics;
    }

    public String translationKey() {
        return "tablet.mantahcorp.section." + name().toLowerCase(Locale.ROOT);
    }
}
