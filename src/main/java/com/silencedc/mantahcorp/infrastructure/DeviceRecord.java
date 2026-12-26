package com.silencedc.mantahcorp.infrastructure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.UUID;

/**
 * A block the facility has to find again without searching the world: a control panel and what it
 * controls, a floor marker and its name, or something that lights up during an alarm.
 */
public record DeviceRecord(Type type, String dimension, BlockPos pos, Optional<UUID> target, String name) {
    public enum Type {
        PANEL, FLOOR, ALARM,
        /** What a treatment bay works with, and the panel at a quarantine area. */
        ARM, MONITOR, CABINET, QUARANTINE_PANEL,
        /** The corner of a wall of monitors, and a console. The name of a console is the place of its screen, if it was chosen. */
        SCREEN, CONSOLE,
        /** A storage bay for robots. Its name lists who is inside. */
        STORAGE,
        /** Where supplies are kept, eaten and drunk, and where the seaplane lands. */
        DEPOT, FEEDER, TROUGH, BEACON,
        /** The parts of a power grid. */
        GENERATOR, BATTERY, DISTRIBUTOR, PANEL_SOLAR,
        /** Where samples are analyzed, and where robots are repaired and upgraded. */
        ANALYZER, WORKBENCH,
        /** Where experiments with dinosaurs happen. */
        POST;

        static final Codec<Type> CODEC = MoreCodecs.enumByName(Type.class);
    }

    public static final Codec<DeviceRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            Type.CODEC.fieldOf("type").forGetter(DeviceRecord::type),
            Codec.STRING.fieldOf("dimension").forGetter(DeviceRecord::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(DeviceRecord::pos),
            MoreCodecs.UUID_STRING.optionalFieldOf("target").forGetter(DeviceRecord::target),
            Codec.STRING.optionalFieldOf("name", "").forGetter(DeviceRecord::name)
    ).apply(i, DeviceRecord::new));

    public DeviceRecord controlling(Optional<UUID> target) {
        return new DeviceRecord(type, dimension, pos, target, name);
    }

    public DeviceRecord at(BlockPos pos) {
        return new DeviceRecord(type, dimension, pos, target, name);
    }

    public DeviceRecord named(String name) {
        return new DeviceRecord(type, dimension, pos, target, name);
    }

    public boolean isAt(Level level, BlockPos pos) {
        return this.pos.equals(pos) && isIn(level);
    }

    public boolean isIn(Level level) {
        return level.dimension().location().toString().equals(dimension);
    }
}
