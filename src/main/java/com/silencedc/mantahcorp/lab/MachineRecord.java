package com.silencedc.mantahcorp.lab;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The technical state of one robot, also while it is not loaded.
 *
 * @param health  from 0 to 1, when it was last seen
 * @param wear    from 0 to 1
 * @param ordered what a workbench shall build in next
 * @param service somebody wants it repaired, even if it could wait
 */
public record MachineRecord(UUID unit, float health, float wear, List<Upgrade> upgrades, Optional<Upgrade> ordered, boolean service) {
    /** Below this health, or above this wear, it goes to a workbench by itself. */
    public static final float HURT = 0.6F;
    public static final float WORN = 0.6F;
    /** From here on it is slower. */
    public static final float TIRED = 0.8F;

    public static final Codec<MachineRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("unit").forGetter(MachineRecord::unit),
            Codec.FLOAT.optionalFieldOf("health", 1F).forGetter(MachineRecord::health),
            Codec.FLOAT.optionalFieldOf("wear", 0F).forGetter(MachineRecord::wear),
            Upgrade.CODEC.listOf().optionalFieldOf("upgrades", List.of()).forGetter(MachineRecord::upgrades),
            Upgrade.CODEC.optionalFieldOf("ordered").forGetter(MachineRecord::ordered),
            Codec.BOOL.optionalFieldOf("service", false).forGetter(MachineRecord::service)
    ).apply(i, MachineRecord::new));

    public static MachineRecord fresh(UUID unit) {
        return new MachineRecord(unit, 1, 0, List.of(), Optional.empty(), false);
    }

    public boolean has(Upgrade upgrade) {
        return upgrades.contains(upgrade);
    }

    public boolean needsRepair() {
        return health < HURT || wear > WORN || service && (health < 0.995F || wear > 0.01F);
    }

    /** Parts for a repair, from one for scratches to six for a wreck. */
    public int repairParts() {
        return Math.max(1, Math.round((1 - health) * 4 + wear * 2));
    }

    public MachineRecord seen(float health, float wear) {
        return new MachineRecord(unit, health, wear, upgrades, ordered, service);
    }

    public MachineRecord ordering(Upgrade upgrade) {
        return new MachineRecord(unit, health, wear, upgrades, Optional.of(upgrade), service);
    }

    public MachineRecord withoutOrder() {
        return new MachineRecord(unit, health, wear, upgrades, Optional.empty(), false);
    }

    public MachineRecord wantingService() {
        return new MachineRecord(unit, health, wear, upgrades, ordered, true);
    }

    public MachineRecord repaired() {
        return new MachineRecord(unit, 1, 0, upgrades, ordered, false);
    }

    /** What was ordered is built in now. */
    public MachineRecord upgraded() {
        List<Upgrade> all = new ArrayList<>(upgrades);
        ordered.filter(upgrade -> !all.contains(upgrade)).ifPresent(all::add);
        return new MachineRecord(unit, health, wear, List.copyOf(all), Optional.empty(), service);
    }
}
