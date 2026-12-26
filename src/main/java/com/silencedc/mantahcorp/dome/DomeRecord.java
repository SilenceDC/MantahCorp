package com.silencedc.mantahcorp.dome;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * One dome, as it is saved and as clients know it.
 *
 * @param center the block above the middle of the floor
 * @param facing where the first entrance points
 * @param dig    whether it made its own room in the ground
 * @param supports whether metal bars hold the glass
 * @param sky    whether the artificial sky is switched on
 * @param step   how far the current building work has come
 * @param area   the containment area that was made for it
 * @param net    an aviary: a steel net under the real sky instead of glass with an artificial one
 * @param holograms whether panels about its dinosaurs float in the sky
 */
public record DomeRecord(UUID id, String name, String dimension, BlockPos center, DomeShape shape, Direction facing, DomeEntrances entrances,
                         boolean dig, boolean supports, Stage stage, int step, boolean sky, Climate climate, Optional<UUID> area, List<UUID> doors, boolean holograms, boolean net) {
    /** One of glass. */
    public DomeRecord(UUID id, String name, String dimension, BlockPos center, DomeShape shape, Direction facing, DomeEntrances entrances,
                      boolean dig, boolean supports, Stage stage, int step, boolean sky, Climate climate, Optional<UUID> area, List<UUID> doors, boolean holograms) {
        this(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, false);
    }

    public enum Stage {
        BUILDING, READY,
        /** Its support bars are being put in or taken out. Everything else goes on. */
        REFITTING,
        REMOVING;

        public static final Codec<Stage> CODEC = MoreCodecs.enumByName(Stage.class);
    }

    private static final Codec<DomeShape> SHAPE = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("radius").forGetter(DomeShape::radius),
            Codec.INT.fieldOf("height").forGetter(DomeShape::height)
    ).apply(i, DomeShape::new));

    /** As many fields as fit into one group. */
    private static final MapCodec<DomeRecord> GLASS = RecordCodecBuilder.mapCodec(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(DomeRecord::id),
            Codec.STRING.fieldOf("name").forGetter(DomeRecord::name),
            Codec.STRING.fieldOf("dimension").forGetter(DomeRecord::dimension),
            BlockPos.CODEC.fieldOf("center").forGetter(DomeRecord::center),
            SHAPE.fieldOf("shape").forGetter(DomeRecord::shape),
            Direction.CODEC.fieldOf("facing").forGetter(DomeRecord::facing),
            DomeEntrances.CODEC.fieldOf("entrances").forGetter(DomeRecord::entrances),
            Codec.BOOL.fieldOf("dig").forGetter(DomeRecord::dig),
            Codec.BOOL.fieldOf("supports").forGetter(DomeRecord::supports),
            Stage.CODEC.fieldOf("stage").forGetter(DomeRecord::stage),
            Codec.INT.fieldOf("step").forGetter(DomeRecord::step),
            Codec.BOOL.fieldOf("sky").forGetter(DomeRecord::sky),
            Climate.CODEC.fieldOf("climate").forGetter(DomeRecord::climate),
            MoreCodecs.UUID_STRING.optionalFieldOf("area").forGetter(DomeRecord::area),
            MoreCodecs.UUID_STRING.listOf().fieldOf("doors").forGetter(DomeRecord::doors),
            // Added in 0.10.0.
            Codec.BOOL.optionalFieldOf("holograms", true).forGetter(DomeRecord::holograms)
    ).apply(i, DomeRecord::new));

    public static final Codec<DomeRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            GLASS.forGetter(dome -> dome),
            // Added in 1.6.0.
            Codec.BOOL.optionalFieldOf("net", false).forGetter(DomeRecord::net)
    ).apply(i, DomeRecord::withNet));

    public DomeRecord withNet(boolean net) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord at(Stage stage, int step) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord with(Climate climate) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord withSupports(boolean supports) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    /** True once it is closed and its sky can be shown. */
    public boolean stands() {
        return stage == Stage.READY || stage == Stage.REFITTING;
    }

    public DomeRecord withSky(boolean sky) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord withHolograms(boolean holograms) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord named(String name) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord withArea(Optional<UUID> area) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, doors, holograms, net);
    }

    public DomeRecord withDoors(List<UUID> doors) {
        return new DomeRecord(id, name, dimension, center, shape, facing, entrances, dig, supports, stage, step, sky, climate, area, List.copyOf(doors), holograms, net);
    }

    public boolean isIn(Level level) {
        return level.dimension().location().toString().equals(dimension);
    }

    /** From the middle of the floor to a place. */
    public Vec3 inward(Vec3 place) {
        return new Vec3(place.x - center.getX() - 0.5, place.y - center.getY(), place.z - center.getZ() - 0.5);
    }

    /** True between the floor and the ceiling. The floor may be this much lower than the middle. */
    public boolean contains(Vec3 place, double below) {
        Vec3 in = inward(place);
        return in.y >= -below && shape.contains(in.x, Math.max(0, in.y), in.z, 0);
    }

    public List<DomeShape.Entrance> tunnels() {
        return shape.entrances(entrances, facing);
    }
}
