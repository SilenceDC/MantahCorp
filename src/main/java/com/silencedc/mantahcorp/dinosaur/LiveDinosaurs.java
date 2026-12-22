package com.silencedc.mantahcorp.dinosaur;

import net.minecraft.world.entity.Entity;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Every loaded dinosaur on the server, kept current by entity join and leave events. Systems look
 * dinosaurs up here instead of scanning the world.
 */
public final class LiveDinosaurs {
    private final Map<UUID, Entity> loaded = new LinkedHashMap<>();

    void add(Entity dinosaur) {
        loaded.put(dinosaur.getUUID(), dinosaur);
    }

    void remove(Entity dinosaur) {
        // Changing dimension creates a second object with the same id; only drop the one that left.
        loaded.remove(dinosaur.getUUID(), dinosaur);
    }

    void clear() {
        loaded.clear();
    }

    public Optional<Entity> find(UUID id) {
        return Optional.ofNullable(loaded.get(id)).filter(entity -> !entity.isRemoved());
    }

    public Collection<Entity> all() {
        return Collections.unmodifiableCollection(loaded.values());
    }
}
