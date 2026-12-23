package com.silencedc.mantahcorp.containment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.silencedc.mantahcorp.core.FacilityPos;
import com.silencedc.mantahcorp.core.MoreCodecs;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A named box of blocks that dinosaurs can be assigned to. Both corners are inclusive.
 *
 * @param sealed whether its doors are in lockdown
 * @param doors  the doors and gates that belong to it
 * @param purpose whether dinosaurs live here or only stay for a while
 */
public record ContainmentArea(UUID id, String name, String dimension,
                              int minX, int minY, int minZ, int maxX, int maxY, int maxZ, AreaResponse response,
                              boolean sealed, List<UUID> doors, AreaPurpose purpose) {
    public static final Codec<ContainmentArea> CODEC = RecordCodecBuilder.create(i -> i.group(
            MoreCodecs.UUID_STRING.fieldOf("id").forGetter(ContainmentArea::id),
            Codec.STRING.fieldOf("name").forGetter(ContainmentArea::name),
            Codec.STRING.fieldOf("dimension").forGetter(ContainmentArea::dimension),
            Codec.INT.fieldOf("min_x").forGetter(ContainmentArea::minX),
            Codec.INT.fieldOf("min_y").forGetter(ContainmentArea::minY),
            Codec.INT.fieldOf("min_z").forGetter(ContainmentArea::minZ),
            Codec.INT.fieldOf("max_x").forGetter(ContainmentArea::maxX),
            Codec.INT.fieldOf("max_y").forGetter(ContainmentArea::maxY),
            Codec.INT.fieldOf("max_z").forGetter(ContainmentArea::maxZ),
            // Added in 0.8.0.
            AreaResponse.CODEC.optionalFieldOf("response", AreaResponse.FACILITY).forGetter(ContainmentArea::response),
            // Added in 0.10.0.
            Codec.BOOL.optionalFieldOf("sealed", false).forGetter(ContainmentArea::sealed),
            MoreCodecs.UUID_STRING.listOf().optionalFieldOf("doors", List.of()).forGetter(ContainmentArea::doors),
            // Added in 0.11.0.
            AreaPurpose.CODEC.optionalFieldOf("purpose", AreaPurpose.PADDOCK).forGetter(ContainmentArea::purpose)
    ).apply(i, ContainmentArea::new));

    /** Accepts the corners in any order. */
    public static ContainmentArea between(UUID id, String name, String dimension,
                                          int x1, int y1, int z1, int x2, int y2, int z2) {
        return new ContainmentArea(id, name, dimension,
                Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2), AreaResponse.FACILITY, false, List.of(), AreaPurpose.PADDOCK);
    }

    public ContainmentArea with(AreaResponse response) {
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed, doors, purpose);
    }

    public ContainmentArea with(AreaPurpose purpose) {
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed, doors, purpose);
    }

    public ContainmentArea named(String name) {
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed, doors, purpose);
    }

    public ContainmentArea withSeal(boolean sealed) {
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed, doors, purpose);
    }

    public ContainmentArea withDoor(UUID door) {
        if (doors.contains(door)) {
            return this;
        }
        List<UUID> more = new ArrayList<>(doors);
        more.add(door);
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed, List.copyOf(more), purpose);
    }

    public ContainmentArea withoutDoor(UUID door) {
        return new ContainmentArea(id, name, dimension, minX, minY, minZ, maxX, maxY, maxZ, response, sealed,
                doors.stream().filter(other -> !other.equals(door)).toList(), purpose);
    }

    public AABB box() {
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    public boolean contains(FacilityPos pos) {
        return dimension.equals(pos.dimension())
                && pos.x() >= minX && pos.x() < maxX + 1
                && pos.y() >= minY && pos.y() < maxY + 1
                && pos.z() >= minZ && pos.z() < maxZ + 1;
    }
}
