package com.silencedc.mantahcorp.infrastructure;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToDoubleFunction;

/**
 * Finds out which elevator to take first when a place cannot be reached on foot. It may take more than one: down into
 * a corridor, and up again somewhere else. Nobody knows which landings are connected, so a way that comes out close to
 * the place is trusted more than one that leaves a long walk at the end.
 */
public final class ElevatorPlanner {
    /** Heights that differ less than this are the same floor. */
    public static final double SAME_FLOOR = 4;
    /** Calling and waiting, in blocks of way. */
    private static final double RIDE = 12;
    private static final double LAST_WALK = 3;
    /** Every block of height that is left after the last ride. */
    private static final double WRONG_HEIGHT = 20;

    /** Where people get on and off, from the bottom up. */
    public record Shaft(UUID id, List<Vec3> landings) {}

    public record Leg(UUID shaft, int from, int to) {}

    private record Stop(Shaft shaft, int landing) {
        Vec3 place() {
            return shaft.landings.get(landing);
        }
    }

    /**
     * @param avoid  elevators that led nowhere
     * @param reach  how far the first elevator may be
     * @param toGoal how far it is from a landing to the place, on foot
     */
    public static Optional<Leg> first(Vec3 start, Vec3 goal, List<Shaft> shafts, Set<UUID> avoid, double reach, ToDoubleFunction<Vec3> toGoal) {
        List<Stop> stops = new ArrayList<>();
        for (Shaft shaft : shafts) {
            if (!avoid.contains(shaft.id)) {
                for (int i = 0; i < shaft.landings.size(); i++) {
                    stops.add(new Stop(shaft, i));
                }
            }
        }
        int n = stops.size();
        // Before and after a ride, because two walks in a row would only be a detour, and so would two rides.
        double[] waiting = new double[n];
        double[] arrived = new double[n];
        Leg[] legWaiting = new Leg[n];
        Leg[] legArrived = new Leg[n];
        Arrays.fill(waiting, Double.MAX_VALUE);
        Arrays.fill(arrived, Double.MAX_VALUE);
        for (int i = 0; i < n; i++) {
            Vec3 place = stops.get(i).place();
            if (sameFloor(start, place) && start.distanceTo(place) < reach) {
                waiting[i] = start.distanceTo(place);
            }
        }
        boolean better = true;
        for (int round = 0; better && round <= n; round++) {
            better = false;
            for (int i = 0; i < n; i++) {
                Stop a = stops.get(i);
                for (int j = 0; j < n; j++) {
                    Stop b = stops.get(j);
                    if (waiting[i] < Double.MAX_VALUE && a.shaft == b.shaft && i != j) {
                        double cost = waiting[i] + RIDE + Math.abs(a.place().y - b.place().y);
                        if (cost < arrived[j]) {
                            arrived[j] = cost;
                            legArrived[j] = legWaiting[i] != null ? legWaiting[i] : new Leg(a.shaft.id, a.landing, b.landing);
                            better = true;
                        }
                    }
                    if (arrived[i] < Double.MAX_VALUE && a.shaft != b.shaft && sameFloor(a.place(), b.place())) {
                        double cost = arrived[i] + a.place().distanceTo(b.place());
                        if (cost < waiting[j]) {
                            waiting[j] = cost;
                            legWaiting[j] = legArrived[i];
                            better = true;
                        }
                    }
                }
            }
        }
        Leg best = null;
        double shortest = Double.MAX_VALUE;
        double off = Math.abs(goal.y - start.y);
        for (int i = 0; i < n; i++) {
            Vec3 place = stops.get(i).place();
            double left = Math.abs(goal.y - place.y);
            if (arrived[i] == Double.MAX_VALUE || left > SAME_FLOOR && left > off - 1) {
                continue;
            }
            double cost = arrived[i] + LAST_WALK * toGoal.applyAsDouble(place) + WRONG_HEIGHT * Math.max(0, left - SAME_FLOOR);
            if (cost < shortest) {
                shortest = cost;
                best = legArrived[i];
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean sameFloor(Vec3 a, Vec3 b) {
        return Math.abs(a.y - b.y) <= SAME_FLOOR;
    }

    private ElevatorPlanner() {}
}
