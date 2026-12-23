package com.silencedc.mantahcorp.infrastructure;

import java.util.Locale;

/** How connecting marked blocks went. Every answer but CONNECTED explains what to change. */
public enum Connection {
    CONNECTED, NOT_FLAT, GAPS, TOO_LARGE, TOO_SMALL, ALREADY_USED, NO_PLATFORM, HAS_CONTENTS, DIFFERENT_WORLD;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
