package com.silencedc.mantahcorp.facility;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.silencedc.mantahcorp.facility.FacilitySettings.Setting;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacilitySettingsTest {
    @Test
    void everySettingGoesRoundAndBackAndIsSaved() {
        for (Setting setting : Setting.values()) {
            FacilitySettings settings = FacilitySettings.DEFAULT;
            Set<String> seen = new HashSet<>();
            while (seen.add(settings.value(setting))) {
                FacilitySettings next = settings.turned(setting, true);
                assertEquals(settings, next.turned(setting, false), setting.name());
                var saved = FacilitySettings.CODEC.encodeStart(JsonOps.INSTANCE, next).getOrThrow();
                assertEquals(next, FacilitySettings.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
                settings = next;
            }
            assertTrue(seen.size() >= 2, setting.name());
            assertEquals(FacilitySettings.DEFAULT, settings, setting + " does not come back to where it began");
            assertEquals(setting, Setting.of(setting.id()).orElseThrow());
        }
    }

    @Test
    void olderWorldsGetTheDefaults() {
        assertEquals(FacilitySettings.DEFAULT, FacilitySettings.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
        assertEquals(OperationsRecord.EMPTY, OperationsRecord.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
    }
}
