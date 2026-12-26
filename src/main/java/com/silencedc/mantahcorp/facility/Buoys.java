package com.silencedc.mantahcorp.facility;

import com.silencedc.mantahcorp.containment.ContainmentArea;
import com.silencedc.mantahcorp.log.LogEntry.Severity;
import com.silencedc.mantahcorp.registry.ModSounds;
import com.silencedc.mantahcorp.sea.BuoyBlock;
import com.silencedc.mantahcorp.sea.BuoyBlockEntity;
import com.silencedc.mantahcorp.sea.SeaWall;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Energy walls between buoys. They stop dinosaurs in the water, and nobody else. A dinosaur that robots lead home passes.
 */
public final class Buoys {
    /** How far a dinosaur can have been from a wall a tick ago, if it is on the other side now. */
    private static final double FASTEST = 6;
    private static final int SOUND_INTERVAL = 30;
    private static final int LED_FOR = 40;

    private record Pair(UUID wall, UUID dinosaur) {}

    private final Facility facility;
    private final FacilityData data;
    /** The last buoy of each person. The next one is connected to it. */
    private final Map<UUID, BlockPos> last = new HashMap<>();
    /** On which side of a wall a dinosaur was. */
    private final Map<Pair, Double> sides = new HashMap<>();
    private final Map<UUID, Long> heard = new HashMap<>();
    private final Map<UUID, Long> led = new HashMap<>();

    Buoys(Facility facility) {
        this.facility = facility;
        this.data = facility.data();
    }

    public Collection<SeaWall> walls() {
        return data.seaWalls();
    }

    // --- Building ---

    public void placed(ServerPlayer player, BlockPos pos) {
        connectTo(player, pos);
    }

    /** Connects the last buoy of this person to another, and goes on from there. */
    public void connectTo(ServerPlayer player, BlockPos pos) {
        BlockPos from = last.put(player.getUUID(), pos.immutable());
        ServerLevel level = player.serverLevel();
        if (from == null || from.equals(pos) || !(level.getBlockState(from).getBlock() instanceof BuoyBlock)) {
            tell(player, "first", SeaWall.LONGEST);
            return;
        }
        if (Math.sqrt(from.distSqr(pos)) > SeaWall.LONGEST) {
            tell(player, "far", SeaWall.LONGEST);
            return;
        }
        Optional<ContainmentArea> area = connect(level, from, pos);
        if (area.isPresent()) {
            last.remove(player.getUUID());
            tell(player, "closed", area.get().name());
        } else {
            tell(player, "connected", (int) Math.round(Math.sqrt(from.distSqr(pos))));
        }
    }

    /** Returns the area inside if that closed a ring. */
    public Optional<ContainmentArea> connect(ServerLevel level, BlockPos a, BlockPos b) {
        if (a.getX() == b.getX() && a.getZ() == b.getZ() || data.seaWalls().stream().anyMatch(wall -> wall.isIn(level) && wall.touches(a) && wall.touches(b))) {
            return Optional.empty();
        }
        List<BlockPos> ring = path(level, a, b);
        boolean gate = level.getBlockState(a).getBlock() instanceof BuoyBlock one && one.isGate() && level.getBlockState(b).getBlock() instanceof BuoyBlock two && two.isGate();
        data.put(new SeaWall(UUID.randomUUID(), level.dimension().location().toString(), a.immutable(), b.immutable(), gate, false));
        show(level, a);
        show(level, b);
        level.playSound(null, b, ModSounds.BARRIER_ON.get(), SoundSource.BLOCKS, 0.8F, 0.8F);
        return ring.size() < 3 ? Optional.empty() : lagoon(level, ring);
    }

    /** The buoys from one to another along the walls, or empty. */
    private List<BlockPos> path(ServerLevel level, BlockPos from, BlockPos to) {
        Map<BlockPos, BlockPos> before = new HashMap<>();
        Deque<BlockPos> open = new ArrayDeque<>(List.of(from));
        before.put(from, from);
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            if (at.equals(to)) {
                List<BlockPos> path = new ArrayList<>(List.of(at));
                while (!at.equals(from)) {
                    at = before.get(at);
                    path.add(at);
                }
                return path;
            }
            for (SeaWall wall : data.seaWalls()) {
                if (wall.isIn(level) && wall.touches(at) && before.putIfAbsent(wall.other(at), at) == null) {
                    open.add(wall.other(at));
                }
            }
        }
        return List.of();
    }

    /** The water inside a ring becomes an area, so dinosaurs can live there and are missed if they are gone. */
    private Optional<ContainmentArea> lagoon(ServerLevel level, List<BlockPos> ring) {
        int minX = ring.stream().mapToInt(BlockPos::getX).min().orElseThrow();
        int maxX = ring.stream().mapToInt(BlockPos::getX).max().orElseThrow();
        int minZ = ring.stream().mapToInt(BlockPos::getZ).min().orElseThrow();
        int maxZ = ring.stream().mapToInt(BlockPos::getZ).max().orElseThrow();
        int top = ring.stream().mapToInt(BlockPos::getY).max().orElseThrow();
        int bottom = top;
        for (int x = minX; x <= maxX; x += 2) {
            for (int z = minZ; z <= maxZ; z += 2) {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top - 1, z);
                while (pos.getY() > level.getMinBuildHeight() && !level.getFluidState(pos).isEmpty()) {
                    pos.move(0, -1, 0);
                }
                bottom = Math.min(bottom, pos.getY());
            }
        }
        for (int number = 1; ; number++) {
            String name = "Lagoon " + number;
            if (facility.areaByName(name).isEmpty()) {
                ContainmentArea area = ContainmentArea.between(UUID.randomUUID(), name, level.dimension().location().toString(), minX, bottom, minZ, maxX, top + 5, maxZ);
                return facility.addArea(area) ? Optional.of(area) : Optional.empty();
            }
        }
    }

    /** A gate opens and closes. Any other buoy is where the next wall starts. */
    public void use(ServerPlayer player, BlockPos pos) {
        List<SeaWall> gates = data.seaWalls().stream().filter(wall -> wall.isIn(player.level()) && wall.gate() && wall.touches(pos)).toList();
        if (gates.isEmpty()) {
            last.put(player.getUUID(), pos.immutable());
            tell(player, player.level().getBlockState(pos).getBlock() instanceof BuoyBlock buoy && buoy.isGate() ? "gate_alone" : "next");
            return;
        }
        boolean open = !gates.getFirst().open();
        gates.forEach(gate -> setOpen(gate.id(), open));
        tell(player, open ? "opened" : "shut");
    }

    public boolean setOpen(UUID id, boolean open) {
        SeaWall wall = data.seaWall(id);
        if (wall == null || !wall.gate() || wall.open() == open) {
            return false;
        }
        data.put(wall.opened(open));
        ServerLevel level = facility.levelOf(wall.dimension());
        if (level != null) {
            show(level, wall.a());
            show(level, wall.b());
            level.playSound(null, wall.a(), open ? ModSounds.BARRIER_OFF.get() : ModSounds.BARRIER_ON.get(), SoundSource.BLOCKS, 1, 0.8F);
        }
        sides.keySet().removeIf(pair -> pair.wall.equals(id));
        facility.log(Severity.INFO, open ? "sea_gate_open" : "sea_gate_shut", "%d, %d".formatted(wall.a().getX(), wall.a().getZ()));
        return true;
    }

    public void removed(Level level, BlockPos pos) {
        for (SeaWall wall : List.copyOf(data.seaWalls())) {
            if (wall.isIn(level) && wall.touches(pos)) {
                data.removeSeaWall(wall.id());
                show((ServerLevel) level, wall.other(pos));
            }
        }
        last.values().removeIf(pos::equals);
    }

    private void show(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BuoyBlockEntity buoy) {
            buoy.show(data.seaWalls().stream().filter(wall -> wall.isIn(level) && wall.touches(pos)).toList());
        }
    }

    private static void tell(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.mantahcorp.buoy." + key, args), true);
    }

    // --- Holding dinosaurs ---

    void tick(long now) {
        if (data.seaWalls().isEmpty()) {
            sides.clear();
            return;
        }
        Set<Pair> seen = new HashSet<>();
        for (Entity dinosaur : facility.liveDinosaurs().all()) {
            for (SeaWall wall : data.seaWalls()) {
                if (!wall.open() && wall.isIn(dinosaur.level())) {
                    hold(wall, dinosaur, seen, now);
                }
            }
        }
        sides.keySet().retainAll(seen);
    }

    private void hold(SeaWall wall, Entity dinosaur, Set<Pair> seen, long now) {
        double half = dinosaur.getBbWidth() / 2 + 0.4;
        double beside = wall.beside(dinosaur.position());
        double along = wall.along(dinosaur.position());
        double over = half / wall.length();
        if (Math.abs(beside) > half + FASTEST || along < -over || along > 1 + over
                || dinosaur.getY() > Math.max(wall.a().getY(), wall.b().getY()) + SeaWall.ABOVE || dinosaur.isPassenger() || isLed(dinosaur)) {
            return;
        }
        Pair pair = new Pair(wall.id(), dinosaur.getUUID());
        seen.add(pair);
        double side = sides.getOrDefault(pair, Math.signum(beside) == 0 ? 1 : Math.signum(beside));
        sides.put(pair, side);
        if (beside * side >= half) {
            return; // On its own side, and far enough away.
        }
        Vec3 normal = wall.normal().scale(side);
        Vec3 back = normal.scale(half - beside * side);
        Vec3 speed = dinosaur.getDeltaMovement();
        double into = speed.dot(normal);
        dinosaur.setDeltaMovement(speed.add(normal.scale(Math.max(0, -into) + 0.12)));
        if (dinosaur.level().noBlockCollision(dinosaur, dinosaur.getBoundingBox().move(back))) {
            dinosaur.setPos(dinosaur.position().add(back));
        }
        dinosaur.hurtMarked = true;
        if (dinosaur instanceof Mob mob && now % 10 == 0) {
            mob.getNavigation().stop();
        }
        if (now - heard.getOrDefault(dinosaur.getUUID(), 0L) > SOUND_INTERVAL) {
            heard.put(dinosaur.getUUID(), now);
            ServerLevel level = (ServerLevel) dinosaur.level();
            Vec3 at = dinosaur.position().subtract(normal.scale(half)).add(0, dinosaur.getBbHeight() / 2, 0);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 20, 0.3, 0.6, 0.3, 0.2);
            level.playSound(null, dinosaur.blockPosition(), ModSounds.BARRIER_HUM.get(), SoundSource.BLOCKS, 1, 1.4F);
        }
    }

    /** A water drone leads this dinosaur home, so walls let it pass. Has to be repeated. */
    public void lead(UUID dinosaur) {
        led.put(dinosaur, facility.now());
    }

    /** Robots bring it home. */
    private boolean isLed(Entity dinosaur) {
        return led.getOrDefault(dinosaur.getUUID(), Long.MIN_VALUE / 2) > facility.now() - LED_FOR;
    }
}
