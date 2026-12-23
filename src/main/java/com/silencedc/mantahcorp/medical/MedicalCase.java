package com.silencedc.mantahcorp.medical;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.Optional;
import java.util.UUID;

/**
 * One dinosaur in medical care, from the alert until it is home again. There is at most one per dinosaur.
 *
 * @param since      when the current stage began
 * @param worst      the worst state it was found in, which decides whether it has to recover afterwards
 * @param bay        the treatment bay that is kept free for it
 * @param stay       the recovery or quarantine area it lives in for now, instead of its own
 * @param origin     where it was found, in case it has no area of its own
 * @param quarantine whether it goes into quarantine after the treatment
 * @param hold       what it waits for, as the last part of a translation key, or empty
 */
public record MedicalCase(UUID dinosaurId, Stage stage, long openedAt, long since, Triage worst, Optional<UUID> bay, Optional<UUID> stay,
                          FacilityPos origin, boolean quarantine, String hold) {
    public enum Stage {
        /** Somebody has to approve it first. */
        WAITING,
        /** A B.R.A.D. goes there and scans it. */
        EXAMINING,
        /** A B.R.A.D. treats it on the spot. */
        FIRST_AID,
        /** It is put to sleep, loaded, and taken to a treatment bay. */
        TRANSPORT,
        /** It lies in the bay, on the deck of the transporter. */
        TREATMENT,
        /** On the way out of the bay. */
        MOVING,
        RECOVERING,
        QUARANTINED,
        /** Well enough to leave quarantine, which a person has to decide. */
        READY,
        /** Somebody called it off. It is not opened again until the dinosaur gets worse, or was well once. */
        DISMISSED;

        public static final Codec<Stage> CODEC = MoreCodecs.enumByName(Stage.class);

        /** While it lives somewhere else than usual. */
        public boolean isStay() {
            return this == RECOVERING || this == QUARANTINED || this == READY;
        }
    }

    public static final Codec<MedicalCase> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("dinosaur").forGetter(MedicalCase::dinosaurId),
            Stage.CODEC.fieldOf("stage").forGetter(MedicalCase::stage),
            Codec.LONG.fieldOf("opened_at").forGetter(MedicalCase::openedAt),
            Codec.LONG.fieldOf("since").forGetter(MedicalCase::since),
            Triage.CODEC.fieldOf("worst").forGetter(MedicalCase::worst),
            MoreCodecs.UUID_STRING.optionalFieldOf("bay").forGetter(MedicalCase::bay),
            MoreCodecs.UUID_STRING.optionalFieldOf("stay").forGetter(MedicalCase::stay),
            FacilityPos.CODEC.fieldOf("origin").forGetter(MedicalCase::origin),
            Codec.BOOL.fieldOf("quarantine").forGetter(MedicalCase::quarantine),
            Codec.STRING.fieldOf("hold").forGetter(MedicalCase::hold)
    ).apply(i, MedicalCase::new));

    public MedicalCase at(Stage stage, long now) {
        return new MedicalCase(dinosaurId, stage, openedAt, now, worst, bay, stay, origin, quarantine, "");
    }

    public MedicalCase holding(String hold) {
        return new MedicalCase(dinosaurId, stage, openedAt, since, worst, bay, stay, origin, quarantine, hold);
    }

    public MedicalCase seenAs(Triage triage) {
        return triage.compareTo(worst) <= 0 ? this : new MedicalCase(dinosaurId, stage, openedAt, since, triage, bay, stay, origin, quarantine, hold);
    }

    public MedicalCase withBay(Optional<UUID> bay) {
        return new MedicalCase(dinosaurId, stage, openedAt, since, worst, bay, stay, origin, quarantine, hold);
    }

    public MedicalCase withStay(Optional<UUID> stay) {
        return new MedicalCase(dinosaurId, stage, openedAt, since, worst, bay, stay, origin, quarantine, hold);
    }

    public MedicalCase withQuarantine(boolean quarantine) {
        return new MedicalCase(dinosaurId, stage, openedAt, since, worst, bay, stay, origin, quarantine, hold);
    }

    public boolean isActive() {
        return stage != Stage.DISMISSED;
    }
}
