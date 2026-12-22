package com.silencedc.mantahcorp.client.tablet;

/**
 * Where everything on the tablet goes, in GUI pixels. Plain arithmetic with no rendering, so tests
 * can prove at every window size that nothing overlaps or leaves the screen.
 */
public record TabletLayout(Rect panel, Rect header, Rect nav, Rect search, Rect stats, Rect list, Rect footer) {
    static final int NAV_ROW = 18;
    static final int LIST_ROW = 24;
    private static final int MARGIN = 6;
    private static final int GAP = 4;

    public record Rect(int x, int y, int width, int height) {
        public int right() {
            return x + width;
        }

        public int bottom() {
            return y + height;
        }

        public boolean contains(double px, double py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        public boolean overlaps(Rect other) {
            return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
        }

        public boolean encloses(Rect other) {
            return other.x >= x && other.y >= y && other.right() <= right() && other.bottom() <= bottom();
        }
    }

    public static TabletLayout compute(int screenWidth, int screenHeight) {
        int width = Math.min(screenWidth - 2 * MARGIN, 520);
        int height = Math.min(screenHeight - 2 * MARGIN, 320);
        Rect panel = new Rect((screenWidth - width) / 2, (screenHeight - height) / 2, width, height);

        int left = panel.x() + 8;
        int right = panel.right() - 8;
        Rect header = new Rect(left, panel.y() + 7, right - left, 14);
        int bodyTop = header.bottom() + GAP + 2;
        int bodyBottom = panel.bottom() - 8;

        int navWidth = Math.clamp(width / 5, 76, 96);
        Rect nav = new Rect(left, bodyTop, navWidth, bodyBottom - bodyTop);

        int contentLeft = nav.right() + GAP + 2;
        int contentWidth = right - contentLeft;
        // The statistics strip (dashboard) and the search bar (lists) share a place; only one is shown.
        Rect stats = new Rect(contentLeft, bodyTop, contentWidth, 26);
        Rect search = new Rect(contentLeft, bodyTop, contentWidth, 14);
        Rect footer = new Rect(contentLeft, bodyBottom - 16, contentWidth, 16);
        int listTop = stats.bottom() + GAP;
        Rect list = new Rect(contentLeft, listTop, contentWidth, footer.y() - GAP - listTop);
        return new TabletLayout(panel, header, nav, search, stats, list, footer);
    }

    public Rect navRow(int index) {
        return new Rect(nav.x(), nav.y() + index * NAV_ROW, nav.width(), NAV_ROW - 2);
    }
}
