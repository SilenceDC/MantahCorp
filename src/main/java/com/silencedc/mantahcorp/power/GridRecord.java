package com.silencedc.mantahcorp.power;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/** Everything that hangs on the same cables, and how it is doing. */
public record GridRecord(UUID id, int number, String dimension, List<BlockPos> generators, List<BlockPos> batteries, List<BlockPos> distributors, List<BlockPos> panels, State state) {
    /**
     * @param stored  energy in the batteries
     * @param fuel    seconds one generator can still run on what is burning
     * @param fuelled how many generators had something to burn when they were last seen
     * @param open    how many solar panels had the sky above them when they were last seen
     * @param sun     what the solar panels deliver
     */
    public record State(double stored, double fuel, int fuelled, boolean on, int supply, int demand, int open, int sun) {
        public static final State DARK = new State(0, 0, 0, false, 0, 0, 0, 0);

        static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.fieldOf("stored").forGetter(State::stored),
                Codec.DOUBLE.fieldOf("fuel").forGetter(State::fuel),
                Codec.INT.fieldOf("fuelled").forGetter(State::fuelled),
                Codec.BOOL.fieldOf("on").forGetter(State::on),
                Codec.INT.fieldOf("supply").forGetter(State::supply),
                Codec.INT.fieldOf("demand").forGetter(State::demand),
                Codec.INT.optionalFieldOf("open", 0).forGetter(State::open),
                Codec.INT.optionalFieldOf("sun", 0).forGetter(State::sun)
        ).apply(i, State::new));
    }

    /** A distributor supplies everything this close, so nobody has to lay a cable to every door. */
    public static final double REACH = 32;

    public static final Codec<GridRecord> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(GridRecord::id),
            Codec.INT.fieldOf("number").forGetter(GridRecord::number),
            Codec.STRING.fieldOf("dimension").forGetter(GridRecord::dimension),
            BlockPos.CODEC.listOf().fieldOf("generators").forGetter(GridRecord::generators),
            BlockPos.CODEC.listOf().fieldOf("batteries").forGetter(GridRecord::batteries),
            BlockPos.CODEC.listOf().fieldOf("distributors").forGetter(GridRecord::distributors),
            BlockPos.CODEC.listOf().optionalFieldOf("panels", List.of()).forGetter(GridRecord::panels),
            State.CODEC.fieldOf("state").forGetter(GridRecord::state)
    ).apply(i, GridRecord::new));

    public GridRecord with(State state) {
        return new GridRecord(id, number, dimension, generators, batteries, distributors, panels, state);
    }

    public Stream<BlockPos> nodes() {
        return Stream.of(generators, batteries, distributors, panels).flatMap(List::stream);
    }

    public double capacity() {
        return batteries.size() * (double) PowerBalance.BATTERY;
    }

    public int percent() {
        return batteries.isEmpty() ? 0 : (int) Math.round(100 * state.stored / capacity());
    }

    /** Whether it reaches something this large at this place. */
    public boolean reaches(String dimension, Vec3 at, double extra) {
        return this.dimension.equals(dimension) && distributors.stream().anyMatch(pos -> pos.getCenter().closerThan(at, REACH + extra));
    }
}
