package com.silencedc.mantahcorp.center;

import com.silencedc.mantahcorp.access.AccessLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * An order from the command center that the tablet has no button for.
 *
 * @param units   who has to do it
 * @param subject the dinosaur or camera it is about
 * @param points  places on the map. Their height means nothing, because a map has none
 * @param a       turn, range, kind of alert or kind of unit
 * @param b       tilt
 */
public record CenterOrder(Kind kind, List<UUID> units, Optional<UUID> subject, List<BlockPos> points, int a, int b, String text) {
    public enum Kind {
        /** Go there and guard the place. */
        MOVE(AccessLevel.SECURITY),
        PATROL(AccessLevel.SECURITY),
        /** Drones form a wall along the points. Without units, free ones nearby come. */
        BARRIER(AccessLevel.SECURITY),
        STAY(AccessLevel.SECURITY),
        /** Look after the facility by themselves. */
        ROUNDS(AccessLevel.SECURITY),
        /** Walk around in the area it is about. */
        INSPECT(AccessLevel.SECURITY),
        CHARGE(AccessLevel.SECURITY),
        STANDBY(AccessLevel.SECURITY),
        /** Send these units, and no others, to an incident. */
        DISPATCH(AccessLevel.SECURITY),
        /** Take units off whatever incident they are on. */
        RECALL(AccessLevel.SECURITY),
        /** One more unit of a kind, or a transporter. */
        REINFORCE(AccessLevel.SECURITY),
        CLEAR_REPORTS(AccessLevel.SECURITY),
        CAMERA_TURN(AccessLevel.SECURITY),
        CAMERA_RANGE(AccessLevel.SECURITY),
        CAMERA_ALERT(AccessLevel.SECURITY),
        CAMERA_NAME(AccessLevel.SECURITY),
        UNIT_NAME(AccessLevel.STAFF),
        /** Switches off the barriers these drones belong to, or all of them if no units are chosen. */
        BARRIER_OFF(AccessLevel.SECURITY);

        private final AccessLevel required;

        Kind(AccessLevel required) {
            this.required = required;
        }

        public AccessLevel required() {
            return required;
        }
    }

    public static final int MOST_UNITS = 128;
    public static final int MOST_POINTS = 32;

    public static final StreamCodec<RegistryFriendlyByteBuf, CenterOrder> STREAM_CODEC = StreamCodec.of((buf, o) -> {
        buf.writeEnum(o.kind);
        buf.writeCollection(o.units, (b, id) -> b.writeUUID(id));
        buf.writeOptional(o.subject, (b, id) -> b.writeUUID(id));
        buf.writeCollection(o.points, (b, pos) -> b.writeBlockPos(pos));
        buf.writeInt(o.a);
        buf.writeInt(o.b);
        buf.writeUtf(o.text, 64);
    }, buf -> new CenterOrder(buf.readEnum(Kind.class), buf.readList(b -> b.readUUID()), buf.readOptional(b -> b.readUUID()), buf.readList(b -> b.readBlockPos()),
            buf.readInt(), buf.readInt(), buf.readUtf(64)));

    public static CenterOrder units(Kind kind, List<UUID> units) {
        return new CenterOrder(kind, units, Optional.empty(), List.of(), 0, 0, "");
    }

    public static CenterOrder places(Kind kind, List<UUID> units, List<BlockPos> points) {
        return new CenterOrder(kind, units, Optional.empty(), points, 0, 0, "");
    }

    public static CenterOrder about(Kind kind, List<UUID> units, UUID subject, int a, int b) {
        return new CenterOrder(kind, units, Optional.of(subject), List.of(), a, b, "");
    }

    public static CenterOrder name(Kind kind, UUID subject, String name) {
        return new CenterOrder(kind, List.of(), Optional.of(subject), List.of(), 0, 0, name);
    }
}
