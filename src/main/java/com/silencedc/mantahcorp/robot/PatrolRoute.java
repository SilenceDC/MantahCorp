package com.silencedc.mantahcorp.robot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import io.netty.buffer.ByteBuf;

import java.util.ArrayList;
import java.util.List;

/** The waypoints marked on a patrol planner. */
public record PatrolRoute(String dimension, List<BlockPos> waypoints) {
    public static final int MAX_WAYPOINTS = 32;
    public static final PatrolRoute EMPTY = new PatrolRoute("", List.of());

    public static final Codec<PatrolRoute> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(PatrolRoute::dimension),
            BlockPos.CODEC.listOf().fieldOf("waypoints").forGetter(PatrolRoute::waypoints)
    ).apply(i, PatrolRoute::new));

    public static final StreamCodec<ByteBuf, PatrolRoute> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, PatrolRoute::dimension,
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_WAYPOINTS)), PatrolRoute::waypoints,
            PatrolRoute::new);

    /** Marking a point in another dimension starts a new route there. */
    PatrolRoute with(String dimension, BlockPos point) {
        List<BlockPos> points = new ArrayList<>(dimension.equals(this.dimension) ? waypoints : List.of());
        points.add(point);
        return new PatrolRoute(dimension, List.copyOf(points));
    }

    PatrolRoute withoutLast() {
        return waypoints.size() <= 1 ? EMPTY : new PatrolRoute(dimension, waypoints.subList(0, waypoints.size() - 1));
    }
}
