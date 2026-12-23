package com.silencedc.mantahcorp.client.infrastructure;

import com.silencedc.mantahcorp.infrastructure.DoorKind;

import java.util.ArrayList;
import java.util.List;

/**
 * The shape of one door leaf, in blocks. X runs from the edge where the leaves meet to the edge that
 * slides into the wall, Y up, Z through the door. Built once for every size.
 */
final class DoorMesh {
    enum Material { PLATE, DARK, STEEL, STRIPES, LAMP }

    /** A flat polygon. Points are x, y, z, u, v. */
    record Face(Material material, float[][] points, float nx, float ny, float nz) {}

    private static final int HUB_SIDES = 8;

    private final List<Face> faces = new ArrayList<>();
    /** The lock in the middle. It sinks into the leaf before the door opens. */
    private final List<Face> lock = new ArrayList<>();
    private List<Face> target = faces;

    DoorMesh(DoorKind kind, float width, float height) {
        if (kind == DoorKind.BARRIER) {
            // Only the outer post and half of the rail. The field between the posts is drawn by the renderer.
            box(Material.DARK, 0, 0, width, 0.06F, 0.16F);
            box(Material.PLATE, width - 0.22F, 0, width, height, 0.2F);
            box(Material.STRIPES, width - 0.24F, 0, width, 0.4F, 0.23F);
            box(Material.STEEL, width - 0.26F, height - 0.16F, width, height, 0.24F);
            for (float y = 0.7F; y < height - 0.3F; y += 0.5F) {
                disc(Material.STEEL, width - 0.11F, y, 0.08F, 0.22F, false);
                disc(Material.LAMP, width - 0.11F, y, 0.05F, 0.24F, false);
            }
            return;
        }
        boolean gate = kind == DoorKind.GATE;
        float edge = gate ? 0.35F : 0.18F;
        float depth = gate ? 0.32F : 0.22F;
        box(Material.DARK, 0, 0, width, height, depth * 0.55F);
        box(Material.PLATE, 0, 0, width, edge, depth);
        box(Material.PLATE, 0, height - edge, width, height, depth);
        box(Material.PLATE, width - edge, edge, width, height - edge, depth);
        box(gate ? Material.STRIPES : Material.PLATE, 0, edge, edge * 0.6F, height - edge, depth * 0.95F);
        float hub = Math.clamp(Math.min(width, height / 2) * 0.55F, 0.25F, gate ? 1.6F : 0.75F);
        float middle = height / 2;
        if (gate) {
            // Heavy ribs, with bolts that reach across to the frame.
            int ribs = Math.max(1, Math.round((width - edge) / 1.4F));
            for (int i = 1; i <= ribs; i++) {
                float x = edge * 0.6F + (width - edge * 1.6F) * i / (ribs + 1F);
                box(Material.PLATE, x - 0.13F, edge, x + 0.13F, height - edge, depth * 0.85F);
            }
            for (float y : new float[]{height * 0.25F, height * 0.75F}) {
                box(Material.STEEL, 0, y - 0.16F, width - edge * 0.5F, y + 0.16F, depth * 1.08F);
            }
            box(Material.STRIPES, 0, 0, width, edge * 0.45F, depth * 1.03F);
        } else {
            float reach = width - edge;
            brace(reach, height - edge, hub, middle, depth * 0.86F);
            brace(reach, edge, hub, middle, depth * 0.86F);
            box(Material.STEEL, hub * 0.8F, middle - 0.07F, width - edge * 0.4F, middle + 0.07F, depth * 0.8F);
        }
        float lamp = gate ? 0.13F : 0.055F;
        for (float y : new float[]{edge / 2, height - edge / 2}) {
            disc(Material.STEEL, width - edge / 2, y, lamp * 1.5F, depth * 1.06F, false);
            disc(Material.LAMP, width - edge / 2, y, lamp, depth * 1.12F, false);
        }
        target = lock;
        disc(Material.PLATE, 0, middle, hub, depth * 1.12F, true);
        disc(Material.DARK, 0, middle, hub * 0.74F, depth * 1.2F, true);
        disc(Material.STEEL, 0, middle, hub * 0.56F, depth * 1.28F, true);
        disc(Material.LAMP, 0, middle, hub * 0.38F, depth * 1.34F, true);
    }

    List<Face> faces() {
        return faces;
    }

    List<Face> lock() {
        return lock;
    }

    /** From the middle to a corner. */
    private void brace(float x, float y, float hub, float middle, float depth) {
        float dx = x;
        float dy = y - middle;
        float length = (float) Math.hypot(dx, dy);
        float half = hub * 0.32F;
        float ox = -dy / length * half;
        float oy = dx / length * half;
        prism(Material.PLATE, depth, new float[][]{
                {Math.max(0, -ox), middle - oy}, {x - Math.max(0, ox), y}, {x, y - Math.signum(dy) * half}, {Math.max(0, ox), middle + oy}});
    }

    private void box(Material material, float x0, float y0, float x1, float y1, float depth) {
        prism(material, depth, new float[][]{{x0, y0}, {x1, y0}, {x1, y1}, {x0, y1}});
    }

    /** Half of a disc if it sits on the edge where the leaves meet. */
    private void disc(Material material, float cx, float cy, float radius, float depth, boolean half) {
        int sides = half ? HUB_SIDES / 2 : HUB_SIDES;
        int count = half ? sides + 1 : sides;
        float[][] points = new float[count][];
        for (int i = 0; i < count; i++) {
            double angle = half ? -Math.PI / 2 + Math.PI * i / sides : Math.PI * 2 * i / sides;
            points[i] = new float[]{cx + (float) Math.cos(angle) * radius, cy + (float) Math.sin(angle) * radius};
        }
        if (half) {
            points[0][0] = cx;
            points[count - 1][0] = cx;
        }
        prism(material, depth, points);
    }

    /** Extends a convex outline to both sides of the door. */
    private void prism(Material material, float depth, float[][] outline) {
        float area = 0;
        for (int i = 0; i < outline.length; i++) {
            float[] a = outline[i];
            float[] b = outline[(i + 1) % outline.length];
            area += a[0] * b[1] - b[0] * a[1];
        }
        int n = outline.length;
        float[][] front = new float[n][];
        float[][] back = new float[n][];
        for (int i = 0; i < n; i++) {
            float[] p = outline[area > 0 ? i : n - 1 - i];
            front[i] = new float[]{p[0], p[1], depth, p[0], -p[1]};
            back[n - 1 - i] = new float[]{p[0], p[1], -depth, p[0], -p[1]};
        }
        target.add(new Face(material, front, 0, 0, 1));
        target.add(new Face(material, back, 0, 0, -1));
        for (int i = 0; i < n; i++) {
            float[] a = front[i];
            float[] b = front[(i + 1) % n];
            float dx = b[0] - a[0];
            float dy = b[1] - a[1];
            float length = (float) Math.hypot(dx, dy);
            if (length > 0.001F) {
                target.add(new Face(material, new float[][]{
                        {a[0], a[1], depth, 0, 0}, {a[0], a[1], -depth, depth * 2, 0},
                        {b[0], b[1], -depth, depth * 2, length}, {b[0], b[1], depth, 0, length}}, dy / length, -dx / length, 0));
            }
        }
    }

    /** Cuts away everything beyond a limit in X, where the leaf is inside the wall. Null if nothing is left. */
    static float[][] clip(float[][] points, float shift, float limit) {
        List<float[]> kept = new ArrayList<>(points.length + 1);
        for (int i = 0; i < points.length; i++) {
            float[] a = points[i];
            float[] b = points[(i + 1) % points.length];
            float da = limit - (a[0] + shift);
            float db = limit - (b[0] + shift);
            if (da >= 0) {
                kept.add(a);
            }
            if (da >= 0 != db >= 0) {
                float t = da / (da - db);
                float[] cut = new float[5];
                for (int k = 0; k < 5; k++) {
                    cut[k] = a[k] + (b[k] - a[k]) * t;
                }
                kept.add(cut);
            }
        }
        return kept.size() < 3 ? null : kept.toArray(float[][]::new);
    }
}
