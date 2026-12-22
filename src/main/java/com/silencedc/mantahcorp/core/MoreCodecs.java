package com.silencedc.mantahcorp.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;

import java.util.Locale;
import java.util.UUID;

public final class MoreCodecs {
    public static final Codec<UUID> UUID_STRING = Codec.STRING.comapFlatMap(MoreCodecs::parseUuid, UUID::toString);

    /** Enums are saved by lower-case name, so reordering constants never corrupts a world. */
    public static <E extends Enum<E>> Codec<E> enumByName(Class<E> type) {
        return Codec.STRING.comapFlatMap(name -> {
            try {
                return DataResult.success(Enum.valueOf(type, name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "Unknown " + type.getSimpleName() + ": " + name);
            }
        }, value -> value.name().toLowerCase(Locale.ROOT));
    }

    private static DataResult<UUID> parseUuid(String text) {
        try {
            return DataResult.success(UUID.fromString(text));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "Invalid UUID: " + text);
        }
    }

    private MoreCodecs() {}
}
