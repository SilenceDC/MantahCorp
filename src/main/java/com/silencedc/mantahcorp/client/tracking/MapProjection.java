package com.silencedc.mantahcorp.client.tracking;

import com.silencedc.mantahcorp.client.tablet.TabletLayout.Rect;

/** Which part of the world a map shows. North is up. Plain arithmetic, so tests can check it. */
public record MapProjection(Rect area, double centerX, double centerZ, double blocksPerPixel) {
    static final double[] SCALES = {0.25, 0.5, 1, 2, 4, 8};

    public double screenX(double worldX) {
        return area.x() + area.width() / 2.0 + (worldX - centerX) / blocksPerPixel;
    }

    public double screenY(double worldZ) {
        return area.y() + area.height() / 2.0 + (worldZ - centerZ) / blocksPerPixel;
    }

    public double worldX(double screenX) {
        return centerX + (screenX - area.x() - area.width() / 2.0) * blocksPerPixel;
    }

    public double worldZ(double screenY) {
        return centerZ + (screenY - area.y() - area.height() / 2.0) * blocksPerPixel;
    }

    public MapProjection movedBy(double pixelsX, double pixelsY) {
        return new MapProjection(area, centerX - pixelsX * blocksPerPixel, centerZ - pixelsY * blocksPerPixel, blocksPerPixel);
    }

    /** What lies under this point of the screen stays there. */
    public MapProjection zoomed(double to, double screenX, double screenY) {
        double x = worldX(screenX);
        double z = worldZ(screenY);
        return new MapProjection(area, x - (screenX - area.x() - area.width() / 2.0) * to, z - (screenY - area.y() - area.height() / 2.0) * to, to);
    }

    /** The smallest scale at which a stretch of this many blocks fits. */
    public static double scaleFor(double blocksWide, double blocksHigh, Rect area) {
        for (double scale : SCALES) {
            if (blocksWide / scale <= area.width() && blocksHigh / scale <= area.height()) {
                return scale;
            }
        }
        return SCALES[SCALES.length - 1];
    }
}
