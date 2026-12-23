package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.BoundaryToolItem;
import com.silencedc.mantahcorp.control.ChipRecord;
import com.silencedc.mantahcorp.dinosaur.DinosaurRecord;
import com.silencedc.mantahcorp.dome.DomeRecord;
import com.silencedc.mantahcorp.dome.PanelRow;
import com.silencedc.mantahcorp.network.TrackingPayloads;
import com.silencedc.mantahcorp.tablet.TabletViews;
import com.silencedc.mantahcorp.tracking.Boundary;
import com.silencedc.mantahcorp.tracking.Hologram;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Tells players what floats around them: panels about dinosaurs for whoever is in a dome, and borders for
 * whoever holds a boundary tool. Twice a second it looks, and it sends only what changed.
 */
public final class Displays {
    private static final int INTERVAL = 10;
    private static final double BOUNDARIES_SEEN_FROM = 200;

    private record Shown(Optional<UUID> dome, List<Hologram> holograms, List<Boundary> boundaries) {
        static final Shown NOTHING = new Shown(Optional.empty(), List.of(), List.of());
    }

    private final Facility facility;
    private final FacilityData data;
    private final Map<UUID, Shown> shown = new HashMap<>();

    Displays(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public void forget(UUID playerId) {
        shown.remove(playerId);
    }

    void tick(long now) {
        if (now % INTERVAL != 0) {
            return;
        }
        Map<UUID, List<Hologram>> known = new HashMap<>();
        for (ServerPlayer player : facility.server().getPlayerList().getPlayers()) {
            DomeRecord dome = facility.domes().near(player.level(), player.position(), 0).orElse(null);
            List<Hologram> holograms = dome == null ? List.of() : known.computeIfAbsent(dome.id(), id -> holograms(dome));
            Shown before = shown.getOrDefault(player.getUUID(), Shown.NOTHING);
            Shown after = new Shown(Optional.ofNullable(dome).map(DomeRecord::id), holograms, boundaries(player));
            if (!after.dome().equals(before.dome()) || !after.holograms().equals(before.holograms())) {
                // Whoever left keeps the last ones, which nobody sees outside.
                after.dome().ifPresent(id -> PacketDistributor.sendToPlayer(player, new TrackingPayloads.ShowHolograms(id, holograms)));
            }
            if (!after.boundaries().equals(before.boundaries())) {
                PacketDistributor.sendToPlayer(player, new TrackingPayloads.ShowBoundaries(after.boundaries()));
            }
            shown.put(player.getUUID(), after);
        }
    }

    /** One panel for every dinosaur that lives in the dome or is in it right now, as far as there is room. */
    public List<Hologram> holograms(DomeRecord dome) {
        if (!dome.holograms() || !dome.stands() || !facility.power().isOn(dome)) {
            return List.of();
        }
        List<Hologram> all = new ArrayList<>();
        Map<UUID, Integer> numbers = new HashMap<>();
        for (DinosaurRecord d : data.dinosaurs()) {
            boolean lives = dome.area().isPresent() && d.areaId().equals(dome.area());
            boolean present = d.lastPosition().dimension().equals(dome.dimension()) && facility.liveDinosaurs().find(d.id()).isPresent()
                    && dome.contains(new Vec3(d.lastPosition().x(), d.lastPosition().y(), d.lastPosition().z()), Domes.AREA_BELOW);
            if (d.alive() && (lives || present)) {
                boolean escaped = facility.security().incident(d.id()).filter(incident -> !incident.ordered()).isPresent();
                all.add(new Hologram(d.id(), d.name(), d.tag(), d.speciesId(), d.health(), d.maxHealth(), d.growthPercent(), d.asleep(),
                        present, escaped, facility.tracking().isTracked(d.id()), chip(d.id())));
                numbers.put(d.id(), d.number());
            }
        }
        // Those in the dome first if there are too many, but always in the same order.
        all.sort(Comparator.comparing((Hologram hologram) -> !hologram.present()).thenComparing(hologram -> numbers.get(hologram.dinosaur())));
        List<Hologram> chosen = new ArrayList<>(all.subList(0, Math.min(PanelRow.MOST, all.size())));
        chosen.sort(Comparator.comparing(hologram -> numbers.get(hologram.dinosaur())));
        return List.copyOf(chosen);
    }

    /** What the control chip does, as the last part of a translation key, or "none". */
    public String chip(UUID dinosaurId) {
        ChipRecord chip = data.chip(dinosaurId);
        return chip == null ? "none" : !chip.active() ? "chip_off" : "control_" + chip.order().name().toLowerCase(Locale.ROOT);
    }

    private List<Boundary> boundaries(ServerPlayer player) {
        if (!(player.getMainHandItem().getItem() instanceof BoundaryToolItem) && !(player.getOffhandItem().getItem() instanceof BoundaryToolItem)) {
            return List.of();
        }
        String dimension = player.level().dimension().location().toString();
        return data.areas().stream().filter(area -> area.dimension().equals(dimension)
                        && area.box().distanceToSqr(player.position()) < BOUNDARIES_SEEN_FROM * BOUNDARIES_SEEN_FROM)
                .map(area -> TabletViews.boundary(facility, area)).toList();
    }
}
