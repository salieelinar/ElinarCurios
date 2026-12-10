package elinarcurios.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Screen offsets use GUI units, with the crosshair at (0,0). */
final class HoneycombLayout {

    static final int PAGE_SIZE = 91;
    private static final double SQRT3 = Math.sqrt(3);
    private static final int[][] DIRECTIONS = { { 1, 0 }, { 1, -1 }, { 0, -1 }, { -1, 0 }, { -1, 1 }, { 0, 1 } };
    private static final List<Cell> GRID = new ArrayList<>();
    private static final double[] CORNER_X = new double[6], CORNER_Y = new double[6];

    static {
        GRID.add(new Cell(0, 0, 0));
        for (int ring = 1; ring <= 12; ring++) {
            int q = -ring, r = ring;
            for (int[] dir : DIRECTIONS) {
                for (int step = 0; step < ring; step++) {
                    GRID.add(new Cell(q, r, ring));
                    q += dir[0];
                    r += dir[1];
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(60 * i - 30);
            CORNER_X[i] = .965 * Math.cos(angle);
            CORNER_Y[i] = .965 * Math.sin(angle);
        }
    }

    static final class Cell {

        final double x, y;
        final int ring;

        Cell(int q, int r, int ring) {
            x = SQRT3 * (q + r * .5);
            y = 1.5 * r;
            this.ring = ring;
        }
    }

    static final class Point {

        final int id;
        double x, y, distance2, assignedX, assignedY;
        double markerX, markerY;
        boolean visible, inFront;
        int previous = -1;

        Point(int id) {
            this.id = id;
        }
    }

    static final class Slot {

        final Point point;
        final Cell cell;
        final double[] vx = new double[6], vy = new double[6];
        double x, y, size, fromX, fromY;
        private double fromSize;
        private double[] fromVx, fromVy;
        private long started;
        int labelWidth = -1, nameWidth, fourGlyphWidth;
        String label;

        Slot(Point point, int index) {
            this.point = point;
            this.cell = GRID.get(index);
            fromX = point.x;
            fromY = point.y;
            point.previous = index;
        }

        void beginMove(Slot old, long now) {
            started = now;
            if (old == null) return;
            fromX = old.x;
            fromY = old.y;
            fromSize = old.size;
            fromVx = old.vx.clone();
            fromVy = old.vy.clone();
        }

        void project(double radius, double shiftX, double shiftY, double sphere, long now, boolean locked) {
            double t = locked ? 1 : Math.min(1, (now - started) / 140_000_000.0);
            double remaining = (1 - t) * (1 - t) * (1 - t);
            double bloom = 1 - remaining;
            double flatX = cell.x * radius + shiftX, flatY = cell.y * radius + shiftY;
            double k = domeScale(flatX, flatY, sphere);
            x = fromX * remaining + flatX * k * bloom;
            y = fromY * remaining + flatY * k * bloom;
            for (int i = 0; i < 6; i++) {
                double a = flatX + radius * CORNER_X[i], b = flatY + radius * CORNER_Y[i];
                double factor = domeScale(a, b, sphere);
                vx[i] = (fromVx == null ? fromX : fromVx[i]) * remaining + a * factor * bloom;
                vy[i] = (fromVy == null ? fromY : fromVy[i]) * remaining + b * factor * bloom;
            }
            size = fromSize * remaining + radius * k * bloom;
        }

        boolean underCrosshair() {
            boolean inside = false;
            for (int i = 0, j = 5; i < 6; j = i++) {
                if ((vy[i] > 0) != (vy[j] > 0) && 0 < vx[i] - vy[i] * (vx[j] - vx[i]) / (vy[j] - vy[i]))
                    inside = !inside;
            }
            return inside;
        }

        /** Width available to a centered caption at this horizontal slice of the projected hexagon. */
        double spanAt(double row) {
            double left = Double.POSITIVE_INFINITY, right = Double.NEGATIVE_INFINITY;
            for (int i = 0, j = 5; i < 6; j = i++) {
                if ((vy[i] > row) == (vy[j] > row)) continue;
                double edge = vx[i] + (row - vy[i]) * (vx[j] - vx[i]) / (vy[j] - vy[i]);
                left = Math.min(left, edge);
                right = Math.max(right, edge);
            }
            return 2 * Math.max(0, Math.min(x - left, right - x));
        }
    }

    // Perspective projection of atan(distance / sphereRadius) onto a convex cap.
    private static double domeScale(double x, double y, double radius) {
        double cos = radius / Math.sqrt(radius * radius + x * x + y * y);
        return cos / (1 + (620.0 / 920.0) * (1 - cos));
    }

    static void sortForCapture(List<Point> points, int lastCenter, double tolerance) {
        points.sort(
            Comparator
                .<Point>comparingDouble(p -> Math.max(0, Math.hypot(p.x, p.y) - (p.id == lastCenter ? tolerance : 0)))
                .thenComparingDouble(p -> p.distance2)
                .thenComparingInt(p -> p.id));
    }

    static List<Slot> assign(List<Point> page, double tolerance) {
        List<Slot> slots = new ArrayList<>(page.size());
        if (page.isEmpty()) return slots;
        Point anchor = page.get(0);
        slots.add(new Slot(anchor, 0));
        List<Point> rest = new ArrayList<>(page.subList(1, page.size()));
        rest.sort(
            Comparator.<Point>comparingDouble(p -> Math.hypot(p.x - anchor.x, p.y - anchor.y))
                .thenComparingInt(p -> p.id));
        double far = Math.max(tolerance * 6, .01);
        for (Point p : rest) far = Math.max(far, Math.hypot(p.x - anchor.x, p.y - anchor.y));
        double scale = Math.max(1.8, Math.sqrt(page.size()) * .95) / far;
        boolean[] used = new boolean[GRID.size()];
        for (Point p : rest) {
            double idealX = (p.x - anchor.x) * scale, idealY = (p.y - anchor.y) * scale;
            int best = -1, bestViolations = Integer.MAX_VALUE;
            double bestCost = Double.POSITIVE_INFINITY;
            for (int i = 1; i < GRID.size(); i++) {
                if (used[i]) continue;
                Cell c = GRID.get(i);
                double cost = Math.hypot(c.x - idealX, c.y - idealY) + .35 * c.ring - (i == p.previous ? .45 : 0);
                if (bestViolations == 0 && cost >= bestCost) continue;
                int violations = 0;
                for (Slot other : slots) {
                    double dx = p.x - other.point.x, dy = p.y - other.point.y;
                    if (Math.abs(dx) > tolerance && dx * (c.x - other.cell.x) < -1e-7) violations++;
                    if (Math.abs(dy) > tolerance && dy * (c.y - other.cell.y) < -1e-7) violations++;
                    if (violations > bestViolations || violations == bestViolations && cost >= bestCost) break;
                }
                if (violations < bestViolations || violations == bestViolations && cost < bestCost) {
                    best = i;
                    bestCost = cost;
                    bestViolations = violations;
                }
            }
            used[best] = true;
            slots.add(new Slot(p, best));
        }
        return slots;
    }
}
