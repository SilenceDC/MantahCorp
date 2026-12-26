package com.silencedc.mantahcorp.vehicle;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Where everybody belongs in a convoy. Only numbers, so tests can go through all of it. */
public final class Column {
    /** Between the bumpers of two that drive behind each other. */
    public static final double GAP = 2.5;
    /** From the middle of one to the middle of the next, side by side. */
    public static final double LANE = 4;
    private static final double BESIDE = 2.5;

    /**
     * @param length in blocks
     * @param flies  above the others, so it takes no room
     */
    public record Member(double length, boolean flies) {}

    /** @param behind the one that leads. Less than 0 is in front of it */
    public record Place(double behind, double side) {}

    /** @param lead which one drives in front of all other vehicles, and is followed */
    public static List<Place> places(List<Member> members, int lead) {
        double[] middle = new double[members.size()];
        double end = 0;
        double last = 0;
        int flying = 0;
        List<Place> places = new ArrayList<>();
        for (int i = 0; i < members.size(); i++) {
            Member member = members.get(i);
            if (member.flies) {
                // Left and right of the one before, and the next pair a little farther back.
                middle[i] = last + flying / 2 * 3;
                places.add(new Place(0, flying % 2 == 0 ? BESIDE : -BESIDE));
                flying++;
                continue;
            }
            flying = 0;
            double start = i == 0 ? 0 : end + GAP;
            last = start + member.length / 2;
            middle[i] = last;
            end = start + member.length;
            places.add(new Place(0, 0));
        }
        for (int i = 0; i < places.size(); i++) {
            places.set(i, new Place(middle[i] - middle[lead], places.get(i).side));
        }
        return places;
    }

    /**
     * Where each one parks.
     *
     * @param yaw     where they look, in degrees
     * @param abreast side by side instead of behind each other
     */
    public static List<Vec3> parking(Vec3 goal, float yaw, List<Member> members, int lead, boolean abreast) {
        Vec3 ahead = ahead(yaw);
        Vec3 left = new Vec3(ahead.z, 0, -ahead.x);
        List<Vec3> spots = new ArrayList<>();
        List<Place> places = places(members, lead);
        int column = 0;
        int before = 0;
        for (int i = 0; i < lead; i++) {
            before += members.get(i).flies ? 0 : 1;
        }
        for (int i = 0; i < members.size(); i++) {
            boolean flies = members.get(i).flies;
            Place place = places.get(i);
            if (abreast) {
                double lane = ((flies ? Math.max(0, column - 1) : column) - before) * LANE;
                spots.add(goal.subtract(left.scale(lane)).add(left.scale(place.side / 2)));
            } else {
                spots.add(goal.subtract(ahead.scale(place.behind)).add(left.scale(place.side)));
            }
            column += flies ? 0 : 1;
        }
        return spots;
    }

    public static Vec3 ahead(float yaw) {
        return new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
    }

    private Column() {}
}
