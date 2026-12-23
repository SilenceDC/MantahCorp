package com.silencedc.mantahcorp.center;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.Optional;
import java.util.UUID;

/**
 * What a wall of monitors shows. Whoever works at a console changes it, and everybody in the room sees it.
 *
 * @param x     the middle of the map
 * @param scale blocks per pixel of the map
 */
public record ScreenState(Page page, double x, double z, double scale, Optional<UUID> camera) {
    public enum Page { OVERVIEW, MAP, FLEET, CAMERAS, EMERGENCY, DOMES, DINOSAURS }

    public static ScreenState fresh(double x, double z) {
        return new ScreenState(Page.OVERVIEW, x, z, 1, Optional.empty());
    }

    /** Whatever a client says, a map stays a map. */
    public ScreenState checked() {
        double limit = 3.0E7;
        return new ScreenState(page, Double.isFinite(x) ? Mth.clamp(x, -limit, limit) : 0, Double.isFinite(z) ? Mth.clamp(z, -limit, limit) : 0,
                Double.isFinite(scale) ? Mth.clamp(scale, 0.25, 8) : 1, camera);
    }

    public void write(FriendlyByteBuf buf) {
        buf.writeEnum(page);
        buf.writeDouble(x);
        buf.writeDouble(z);
        buf.writeDouble(scale);
        buf.writeOptional(camera, (b, id) -> b.writeUUID(id));
    }

    public static ScreenState read(FriendlyByteBuf buf) {
        return new ScreenState(buf.readEnum(Page.class), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readOptional(b -> b.readUUID()));
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Page", page.name());
        tag.putDouble("X", x);
        tag.putDouble("Z", z);
        tag.putDouble("Scale", scale);
        camera.ifPresent(id -> tag.putUUID("Camera", id));
        return tag;
    }

    static ScreenState load(CompoundTag tag) {
        Page page = Page.OVERVIEW;
        for (Page candidate : Page.values()) {
            page = candidate.name().equals(tag.getString("Page")) ? candidate : page;
        }
        return new ScreenState(page, tag.getDouble("X"), tag.getDouble("Z"), tag.getDouble("Scale"),
                tag.hasUUID("Camera") ? Optional.of(tag.getUUID("Camera")) : Optional.empty()).checked();
    }
}
