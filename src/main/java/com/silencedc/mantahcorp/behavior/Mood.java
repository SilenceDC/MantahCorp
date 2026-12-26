package com.silencedc.mantahcorp.behavior;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.util.Mth;

import java.util.Locale;
import java.util.UUID;

/**
 * How a dinosaur feels, and what people found out about it.
 *
 * @param stress  from 0 to 100
 * @param studied whether its character is known
 * @param lessons how often it was trained to come when it is called
 * @param session when it last took part in an experiment, as a game time
 * @param played  when it last had something to do
 */
public record Mood(UUID dinosaur, float stress, boolean studied, int lessons, long session, long played) {
    /** After so many lessons it comes. */
    public static final int TRAINED = 3;

    public static final Codec<Mood> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(Mood::dinosaur),
            Codec.FLOAT.fieldOf("stress").forGetter(Mood::stress),
            Codec.BOOL.optionalFieldOf("studied", false).forGetter(Mood::studied),
            Codec.INT.optionalFieldOf("lessons", 0).forGetter(Mood::lessons),
            Codec.LONG.optionalFieldOf("session", Long.MIN_VALUE / 2).forGetter(Mood::session),
            Codec.LONG.optionalFieldOf("played", 0L).forGetter(Mood::played)
    ).apply(i, Mood::new));

    public enum Level {
        CALM(0), UNEASY(30), STRESSED(60), DISTRESSED(80);

        public final int from;

        Level(int from) {
            this.from = from;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static Mood fresh(UUID dinosaur, long now) {
        return new Mood(dinosaur, 0, false, 0, Long.MIN_VALUE / 2, now);
    }

    public Level level() {
        Level level = Level.CALM;
        for (Level next : Level.values()) {
            if (stress >= next.from) {
                level = next;
            }
        }
        return level;
    }

    public Temperament temperament() {
        return Temperament.of(dinosaur);
    }

    public boolean isTrained() {
        return lessons >= TRAINED;
    }

    public Mood with(float stress) {
        return new Mood(dinosaur, Mth.clamp(stress, 0, 100), studied, lessons, session, played);
    }

    public Mood tested(long now) {
        return new Mood(dinosaur, stress, true, lessons, now, now);
    }

    public Mood taught(long now) {
        return new Mood(dinosaur, stress, studied, lessons + 1, now, now);
    }

    public Mood played(long now) {
        return new Mood(dinosaur, stress, studied, lessons, now, now);
    }
}
