package elinarcurios.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent axial grid. Positions are in tile radii until the final projection into GUI units. */
final class HoneycombLayout {

    static final int PAGE_SIZE = 91;
    private static final double SQRT3 = Math.sqrt(3);
    private static final double CORNER_RADIUS = .965;
    private static final int[][] DIRECTIONS = { { 1, 0 }, { 1, -1 }, { 0, -1 }, { -1, 0 }, { -1, 1 }, { 0, 1 } };
    private static final List<Cell> OFFSETS = new ArrayList<>();
    private static final double[] CORNER_X = new double[6], CORNER_Y = new double[6];

    static {
        OFFSETS.add(new Cell(0, 0));
        // Six rings contain 127 candidates, even if the closest 90 are occupied.
        for (int ring = 1; ring <= 6; ring++) {
            int q = -ring, r = ring;
            for (int[] dir : DIRECTIONS) {
                for (int step = 0; step < ring; step++) {
                    OFFSETS.add(new Cell(q, r));
                    q += dir[0];
                    r += dir[1];
                }
            }
        }
        for (int i = 0; i < 6; i++) {
            double angle = Math.toRadians(60 * i - 30);
            CORNER_X[i] = CORNER_RADIUS * Math.cos(angle);
            CORNER_Y[i] = CORNER_RADIUS * Math.sin(angle);
        }
    }

    static final class Cell {

        final double x, y;
        final int q, r;

        Cell(int q, int r) {
            this.q = q;
            this.r = r;
            x = SQRT3 * (q + r * .5);
            y = 1.5 * r;
        }
    }

    static final class Point {

        final int id;
        double x, y, distance2;
        double markerX, markerY;
        boolean visible, inFront;
        Slot slot;

        Point(int id) {
            this.id = id;
        }
    }

    static final class Slot {

        final Point point;
        final Cell cell;
        final double[] vx = new double[6], vy = new double[6];
        double x, y, size;
        private double lastX, lastY;
        private static final long ENTER = 115_000_000L, EXIT = 90_000_000L;
        private boolean exiting;
        private long started;
        int labelWidth = -1, nameWidth, fourGlyphWidth;
        String label;

        Slot(Point point, Cell cell, long now) {
            this.point = point;
            this.cell = cell;
            lastX = point.x;
            lastY = point.y;
            started = now;
        }

        private double progress(long now) {
            double elapsed = Math.max(0L, now - started);
            return exiting ? Math.max(0, 1 - elapsed / EXIT) : Math.min(1, elapsed / ENTER);
        }

        private void setExiting(boolean exit, long now) {
            if (exiting == exit) return;
            // Reverse in place when a marker crosses the scan boundary twice in quick succession.
            double t = progress(now);
            started = now - Math.round(exit ? (1 - t) * EXIT : t * ENTER);
            exiting = exit;
        }

        void project(double radius, double shiftX, double shiftY, double inverseRadius, long now) {
            double t = progress(now);
            double extent = radius * t * t * (3 - 2 * t);
            double flatX = cell.x * radius + shiftX, flatY = cell.y * radius + shiftY;
            double k = surfaceScale(flatX, flatY, inverseRadius);
            x = flatX * k;
            y = flatY * k;
            for (int i = 0; i < 6; i++) {
                double a = flatX + extent * CORNER_X[i], b = flatY + extent * CORNER_Y[i];
                double factor = surfaceScale(a, b, inverseRadius);
                vx[i] = a * factor;
                vy[i] = b * factor;
            }
            size = extent * k;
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

    static double tanHalfFov(double baseFov) {
        double fov = Double.isFinite(baseFov) ? Math.max(30, Math.min(110, baseFov)) : 70;
        return Math.tan(Math.toRadians(fov * .5));
    }

    static double autoCurvature(double baseFov) {
        // Keep the ratio between the sphere radius and camera focal length fixed.
        return tanHalfFov(baseFov) / tanHalfFov(70);
    }

    static double inverseRadius(double halfHeight, double curvature) {
        return curvature / (1.15 * halfHeight);
    }

    private static double surfaceScale(double x, double y, double inverseRadius) {
        // Zero curvature gives a flat grid. The concave scale stays in [1, 2) even on long pans.
        double depth = Math.sqrt(1 + (x * x + y * y) * inverseRadius * inverseRadius);
        return 2 - 1 / (1 + (1 + 620.0 / 920.0) * (depth - 1));
    }

    static int footerY(double halfHeight) {
        // Leave two lines of text above the hotbar even at the largest GUI scale.
        return (int) Math.min(halfHeight * .76, halfHeight - 43);
    }

    double zoom(List<Slot> page, double radius, double halfHeight, double curvature, long now) {
        // Fit the layout at the time of locking. Panning must not resize the grid.
        double ox = page == slots ? offsetX : 0, oy = page == slots ? offsetY : 0;
        double count = 0, maxY = 0, maxDistance2 = 0;
        for (Slot s : page) {
            double t = s.progress(now);
            count += t;
            double weight = t * t * (3 - 2 * t);
            double x = (s.cell.x + ox) * weight, y = (s.cell.y + oy) * weight;
            maxY = Math.max(maxY, Math.abs(y) + CORNER_RADIUS * weight);
            maxDistance2 = Math.max(maxDistance2, x * x + y * y);
        }
        // Preserve the usual packed-grid scale. Incomplete rings and stronger curves can
        // extend past the hint even when the tile count is low, so also bound their corners.
        double footer = footerY(halfHeight);
        double zoom = Math.min(1, .86 * footer / (radius * Math.sqrt(Math.max(1, count))));
        double edge = (Math.sqrt(maxDistance2) + CORNER_RADIUS) * radius;
        double height = maxY * radius;
        double bend = inverseRadius(halfHeight, curvature);
        double limit = footer - 4;
        if (height * zoom * surfaceScale(0, edge * zoom, bend) <= limit) return zoom;
        // Projected height is monotone. Find the largest safe scale to within 0.1%.
        double low = 0, high = zoom;
        for (int i = 0; i < 10; i++) {
            double mid = (low + high) * .5;
            if (height * mid * surfaceScale(0, edge * mid, bend) <= limit) low = mid;
            else high = mid;
        }
        return low;
    }

    final List<Point> ordered = new ArrayList<>();
    final List<Slot> slots = new ArrayList<>();
    private final Map<Point, Cell> previous = new HashMap<>();
    double offsetX, offsetY;

    void clear() {
        for (Point p : ordered) p.visible = false;
        for (Slot s : slots) s.point.slot = null;
        slots.clear();
        ordered.clear();
        previous.clear();
        offsetX = offsetY = 0;
    }

    void scan(List<Point> captured, long now) {
        boolean changed = captured.size() != ordered.size();
        if (!changed) {
            for (Point p : captured) {
                if (!p.visible) {
                    changed = true;
                    break;
                }
            }
        }
        if (changed) {
            for (Point p : ordered) p.visible = false;
            for (Point p : captured) p.visible = true;
        }

        // Integrate only the common markers' frame-to-frame displacement. Adding/removing a
        // marker must never change the origin, even when the very first marker leaves.
        double dx = 0, dy = 0, tailX = 0, tailY = 0;
        int count = 0, tailCount = 0;
        for (int i = slots.size() - 1; i >= 0; i--) {
            Slot s = slots.get(i);
            Point p = s.point;
            if (s.exiting && s.progress(now) == 0) {
                slots.remove(i);
                p.slot = null;
                continue;
            }
            if (p.visible && !s.exiting) {
                dx += p.x - s.lastX;
                dy += p.y - s.lastY;
                count++;
            } else if (p.visible || p.inFront && captured.isEmpty()) {
                // A quick reversal can bring the last departing tile back before it vanishes.
                tailX += p.x - s.lastX;
                tailY += p.y - s.lastY;
                tailCount++;
            }
            s.lastX = p.x;
            s.lastY = p.y;
            s.setExiting(!p.visible, now);
        }
        if (count > 0) {
            offsetX += dx / count;
            offsetY += dy / count;
        } else if (tailCount > 0) {
            offsetX += tailX / tailCount;
            offsetY += tailY / tailCount;
        }
        if (!changed) return;

        // Keep page one intact. Only unassigned markers compete for newly vacant places.
        captured.sort(
            Comparator.<Point>comparingInt(p -> p.slot == null ? 1 : 0)
                .thenComparingDouble(p -> p.x * p.x + p.y * p.y)
                .thenComparingDouble(p -> p.distance2)
                .thenComparingInt(p -> p.id));
        ordered.clear();
        ordered.addAll(captured);
        int limit = Math.min(PAGE_SIZE, ordered.size());
        if (slots.isEmpty() && limit > 0) {
            previous.clear();
            offsetX = ordered.get(0).x;
            offsetY = ordered.get(0).y;
        }
        for (int i = 0; i < limit; i++) {
            Point p = ordered.get(i);
            if (p.slot != null) continue;
            // On a full page, retire an outgoing tile early instead of hiding a new destination.
            if (slots.size() == PAGE_SIZE) {
                for (int j = 0; j < slots.size(); j++) {
                    if (slots.get(j).exiting) {
                        slots.remove(j).point.slot = null;
                        break;
                    }
                }
            }
            Cell cell = vacant(slots, p.x - offsetX, p.y - offsetY, previous.get(p));
            previous.put(p, cell);
            p.slot = new Slot(p, cell, now);
            slots.add(p.slot);
        }
    }

    void lock() {
        slots.removeIf(s -> {
            if (!s.exiting) return false;
            s.point.slot = null;
            return true;
        });
    }

    List<Slot> lockedPage(int page, long now) {
        if (page == 0) return slots;
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, ordered.size());
        Point center = ordered.get(start);
        List<Slot> result = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            Point p = ordered.get(i);
            Cell cell = vacant(result, p.x - center.x, p.y - center.y, null);
            result.add(new Slot(p, cell, now - Slot.ENTER));
        }
        return result;
    }

    // Search around the projected marker, not around a permanently bounded screen centre.
    private static Cell vacant(List<Slot> used, double x, double y, Cell prior) {
        if (prior != null && Math.hypot(prior.x - x, prior.y - y) < 1.5 && !occupied(used, prior.q, prior.r))
            return prior;
        int r = (int) Math.round(y / 1.5);
        int q = (int) Math.round(x / SQRT3 - r * .5);
        double dx = x - SQRT3 * (q + r * .5), dy = y - 1.5 * r;
        Cell best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (Cell c : OFFSETS) {
            double cost = (dx - c.x) * (dx - c.x) + (dy - c.y) * (dy - c.y);
            if (cost >= distance || occupied(used, q + c.q, r + c.r)) continue;
            distance = cost;
            best = c;
            if (cost < .75) break;
        }
        return new Cell(q + best.q, r + best.r);
    }

    private static boolean occupied(List<Slot> slots, int q, int r) {
        for (Slot s : slots) if (s.cell.q == q && s.cell.r == r) return true;
        return false;
    }

    static Slot pick(List<Slot> slots, Slot last, double radius, boolean scanning) {
        Slot closest = null;
        double best = Double.POSITIVE_INFINITY;
        for (Slot s : slots) {
            if (s.exiting) continue;
            if (s.underCrosshair()) return s;
            if (scanning) {
                double distance = Math.hypot(s.x, s.y) - (s == last ? radius * .12 : 0);
                if (distance < best) {
                    closest = s;
                    best = distance;
                }
            }
        }
        return closest;
    }
}
