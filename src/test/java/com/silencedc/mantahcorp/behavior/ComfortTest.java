package com.silencedc.mantahcorp.behavior;

import com.silencedc.mantahcorp.behavior.Comfort.Cause;
import com.silencedc.mantahcorp.behavior.Comfort.Situation;
import com.silencedc.mantahcorp.behavior.Comfort.Strain;
import com.silencedc.mantahcorp.dome.ClimatePreset;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComfortTest {
    private static Situation in(ClimatePreset likes, ClimatePreset is) {
        return new Situation(likes, is.temperature(), is.humidity(), 90, 90, 1, 0.5, 2, 2, false, true, false, 0);
    }

    private static List<Cause> causes(Situation situation, Temperament temperament) {
        return Comfort.strains(situation, temperament).stream().map(Strain::cause).toList();
    }

    @Test
    void theRightClimateLeavesNothingToWishFor() {
        for (ClimatePreset preset : ClimatePreset.values()) {
            assertEquals(List.of(), Comfort.strains(in(preset, preset), Temperament.BOLD), preset.name());
            assertEquals(preset, Comfort.best(List.of(preset), ClimatePreset.TROPICAL));
        }
    }

    @Test
    void theWrongClimateIsNoticed() {
        assertEquals(Cause.COLD, causes(in(ClimatePreset.DESERT, ClimatePreset.ARCTIC), Temperament.BOLD).getFirst());
        assertEquals(Cause.HOT, causes(in(ClimatePreset.ARCTIC, ClimatePreset.DESERT), Temperament.BOLD).getFirst());
        assertTrue(Comfort.target(Comfort.strains(in(ClimatePreset.DESERT, ClimatePreset.ARCTIC), Temperament.BOLD)) >= 30);
        // Swimmers do not mind.
        assertEquals(List.of(), Comfort.strains(in(null, ClimatePreset.ARCTIC), Temperament.BOLD));
    }

    @Test
    void onlySomeMindVisitors() {
        assertEquals(List.of(Cause.VISITORS), causes(in(ClimatePreset.SWAMP, ClimatePreset.SWAMP), Temperament.SHY));
    }

    @Test
    void everythingAtOnceIsTooMuchAndGoesAwayAgain() {
        List<Strain> strains = Comfort.strains(new Situation(ClimatePreset.DESERT, -30, 90, 0, 0, 0.1F, 5, 3, 0, true, true, true, 30), Temperament.SHY);
        assertEquals(100, Comfort.target(strains));
        assertTrue(strains.getFirst().amount() >= strains.getLast().amount());
        float stress = 0;
        int steps = 0;
        for (; stress < 100; steps++) {
            stress = Comfort.toward(stress, 100);
        }
        assertEquals(100, steps);
        for (; stress > 0 && steps < 300; steps++) {
            stress = Comfort.toward(stress, 0);
        }
        assertEquals(0, stress);
    }

    @Test
    void biomesHaveSensibleTemperatures() {
        assertEquals(20, Comfort.celsius(0.8F));
        assertEquals(42, Comfort.celsius(2));
        assertTrue(Comfort.celsius(-0.5F) < -20);
    }

    @Test
    void everyCharacterIsAboutAsCommon() {
        Map<Temperament, Integer> count = new EnumMap<>(Temperament.class);
        for (int i = 0; i < 4000; i++) {
            count.merge(Temperament.of(UUID.nameUUIDFromBytes(new byte[]{(byte) i, (byte) (i >> 8)})), 1, Integer::sum);
        }
        for (Temperament temperament : Temperament.values()) {
            assertTrue(count.get(temperament) > 800, count.toString());
        }
    }

    @Test
    void levelsFollowStress() {
        Mood mood = Mood.fresh(new UUID(1, 2), 0);
        assertEquals(Mood.Level.CALM, mood.level());
        assertEquals(Mood.Level.UNEASY, mood.with(30).level());
        assertEquals(Mood.Level.STRESSED, mood.with(79).level());
        assertEquals(Mood.Level.DISTRESSED, mood.with(150).level());
        assertEquals(100, mood.with(150).stress());
        assertTrue(mood.taught(1).taught(2).taught(3).isTrained());
    }
}
