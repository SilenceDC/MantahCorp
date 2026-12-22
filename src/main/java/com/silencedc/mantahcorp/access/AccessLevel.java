package com.silencedc.mantahcorp.access;

import com.mojang.serialization.Codec;
import com.silencedc.mantahcorp.core.MoreCodecs;

/** Ordered from least to most trusted. */
public enum AccessLevel {
    NONE, STAFF, SECURITY, ADMIN;

    public static final Codec<AccessLevel> CODEC = MoreCodecs.enumByName(AccessLevel.class);

    public boolean allows(AccessLevel required) {
        return compareTo(required) >= 0;
    }
}
