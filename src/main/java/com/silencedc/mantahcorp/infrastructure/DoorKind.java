package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

public enum DoorKind implements StringRepresentable {
    /** For people and robots. */
    DOOR(8, 6),
    /** For dinosaurs: larger, heavier and slower. */
    GATE(24, 16),
    /** An energy field between two posts. It is down, and rises by itself when a dinosaur escapes or an area is locked down. */
    BARRIER(24, 8);

    public static final Codec<DoorKind> CODEC = MoreCodecs.enumByName(DoorKind.class);

    private final int maxWidth;
    private final int maxHeight;

    DoorKind(int maxWidth, int maxHeight) {
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    public int maxWidth() {
        return maxWidth;
    }

    public int maxHeight() {
        return maxHeight;
    }

    /** Ticks from closed to open. Used by the server for collision and by the client for drawing. */
    public int duration(int width) {
        return this == BARRIER ? 12 : this == DOOR ? 16 + 2 * width : 36 + 2 * width;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
