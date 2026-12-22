package com.silencedc.mantahcorp.tracking;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.UUID;

/**
 * One floating panel in a dome.
 *
 * @param present whether the dinosaur is in the dome right now
 * @param escaped whether units are after it
 * @param chip    what its control chip does, as the last part of a translation key, or "none"
 */
public record Hologram(UUID dinosaur, String name, String tag, String species, float health, float maxHealth, int growth,
                       boolean asleep, boolean present, boolean escaped, boolean tracked, String chip) {
    public static final Codec<Hologram> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(Hologram::dinosaur),
            Codec.STRING.fieldOf("name").forGetter(Hologram::name),
            Codec.STRING.fieldOf("tag").forGetter(Hologram::tag),
            Codec.STRING.fieldOf("species").forGetter(Hologram::species),
            Codec.FLOAT.fieldOf("health").forGetter(Hologram::health),
            Codec.FLOAT.fieldOf("max_health").forGetter(Hologram::maxHealth),
            Codec.INT.fieldOf("growth").forGetter(Hologram::growth),
            Codec.BOOL.fieldOf("asleep").forGetter(Hologram::asleep),
            Codec.BOOL.fieldOf("present").forGetter(Hologram::present),
            Codec.BOOL.fieldOf("escaped").forGetter(Hologram::escaped),
            Codec.BOOL.fieldOf("tracked").forGetter(Hologram::tracked),
            Codec.STRING.fieldOf("chip").forGetter(Hologram::chip)
    ).apply(i, Hologram::new));
}
