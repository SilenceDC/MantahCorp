package com.silencedc.mantahcorp.dinosaur;

import com.silencedc.mantahcorp.core.FacilityPos;

/** Live facts about a loaded dinosaur, free of any Jurassic Reborn type. */
public record DinosaurReading(String speciesId, String speciesName, FacilityPos position,
                              float health, float maxHealth, int growthPercent, String growthStage,
                              boolean asleep, boolean carcass, boolean marine, boolean flying,
                              float width, float height) {}
