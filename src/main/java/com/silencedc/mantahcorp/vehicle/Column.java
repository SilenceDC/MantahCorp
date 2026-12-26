package com.silencedc.mantahcorp.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Where everybody belongs in a convoy. Only numbers, so tests can go through all of it. */
public final class Column {
    /** Between the bumpers of two that drive behind each other. In a narrow place the escort fits in there. */
    public static final double GAP = 3.5;
    /** From the middle of one to the middle of the next, side by side. */
    public static final double LANE = 4;
    /** From the middle of a vehicle to its escort. */
    public static final double BESIDE = 3;
    private static final double[] ROWS = {0, 2.5, -2.5};

    /**
     * @param length  in blocks
     * @param escorts a robot. It takes no room in the line, but goes beside the vehicle it stands behind in the list
     */
    public record Member(double length, boolean escorts) {}

    /**
     * @param behind the one that leads. Less than 0 is in front of it
     * @param side   to the left, or less than 0 to the right
     * @param narrow how far behind it belongs where there is no room at the side
     */
    public record Place(double behind, double side, double narrow) {}

    /** The vehicle a robot escorts: the one before it in the list, or the first one. For a vehicle that is itself. */
    public static int escorted(List<Member> members, int index) {
        for (int i = index; i >= 0; i--) {
            if (!members.get(i).escorts) {
                return i;
            }
        }
        for (int i = index; i < members.size(); i++) {
            if (!members.get(i).escorts) {
                return i;
            }
        }
        return index;
    }

    /** @param lead which one is followed */
    public static List<Place> places(List<Member> members, int lead) {
        double[] middle = new double[members.size()];
        double end = -GAP;
        for (int i = 0; i < members.size(); i++) {
            if (!members.get(i).escorts) {
                middle[i] = end + GAP + members.get(i).length / 2;
                end = middle[i] + members.get(i).length / 2;
            }
        }
        int[] robots = new int[members.size()];
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) {
            int with = escorted(members, i);
            double behind = middle[with] - middle[lead];
            if (!members.get(i).escorts) {
                places.add(new Place(behind, 0, behind));
                continue;
            }
            // In pairs, left and right: first beside the middle, then behind and in front of that, then farther out.
            int number = robots[with]++;
            int pair = number / 2;
            double side = BESIDE + pair / ROWS.length * 2;
            places.add(new Place(behind + ROWS[pair % ROWS.length], number % 2 == 0 ? side : -side, behind + (members.get(with).length + GAP) / 2));
        }
        return places;
    }

    /**
     * Where each one parks.
     *
     * @param yaw     where they look, in degrees
     * @param abreast side by side instead of behind each other. Then the robots stand behind their vehicle
     */
    public static List<Vec3> parking(Vec3 goal, float yaw, List<Member> members, int lead, boolean abreast) {
        Vec3 ahead = ahead(yaw);
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        List<Vec3> spots = new ArrayList<>();
        List<Place> places = places(members, lead);
        int[] robots = new int[members.size()];
        for (int i = 0; i < members.size(); i++) {
            Place place = places.get(i);
            if (!abreast) {
                spots.add(goal.subtract(ahead.scale(place.behind)).add(left.scale(place.side)));
                continue;
            }
            int with = escorted(members, i);
            Vec3 spot = goal.subtract(left.scale((lane(members, with) - lane(members, lead)) * LANE));
            if (members.get(i).escorts) {
                int number = robots[with]++;
                spot = spot.subtract(ahead.scale(members.get(with).length / 2 + 2 + number / 2 * 2.5)).add(left.scale(number % 2 == 0 ? 1 : -1));
            }
            spots.add(spot);
        }
        return spots;
    }

    private static int lane(List<Member> members, int index) {
        return (int) members.subList(0, index).stream().filter(member -> !member.escorts).count();
    }

    public static Vec3 ahead(float yaw) {
        return new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
    }

    private Column() {}
}
