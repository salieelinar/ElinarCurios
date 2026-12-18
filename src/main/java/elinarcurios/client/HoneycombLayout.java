package elinarcurios.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent axial grid for the concave waypoint HUD. */
final class HoneycombLayout {

    static final int PAGE_SIZE = 91;
    private static final double SQRT3 = Math.sqrt(3);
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
            CORNER_X[i] = Math.cos(angle);
            CORNER_Y[i] = Math.sin(angle);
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
        final int hudColor;
        double x, y, distance2;
        double markerX, markerY;
        boolean visible, inFront;
        Slot slot;

        Point(int id) {
            this(id, -1);
        }

        Point(int id, int hudColor) {
            this.id = id;
            this.hudColor = hudColor;
        }
    }

    /** Flat HUD grid translated as one piece, then bent relative to the crosshair. */
    static final class Surface {

        final double halfWidth, halfHeight, focal, pitch, radius;
        private final double inverseRadius;
        private double panX, panY;

        Surface(double halfWidth, double halfHeight, double baseFov, double bendPercent, double tilePercent) {
            this(halfWidth, halfHeight, baseFov, bendPercent, tilePercent, Math.max(18, halfHeight * .10));
        }

        static Surface preview(int bendPercent, int tilePercent) {
            return new Surface(90, 45, 70, bendPercent, tilePercent, 12);
        }

        private Surface(double halfWidth, double halfHeight, double baseFov, double bendPercent, double tilePercent,
            double unit) {
            this.halfWidth = halfWidth;
            this.halfHeight = halfHeight;
            // At 100% the old layout used a .965 tile on a unit grid. Keep the inset
            // independent of the tile slider and the number of destinations.
            radius = unit * .965 * tilePercent / 100;
            pitch = radius + unit * .035;
            inverseRadius = bendPercent / (100 * 1.15 * halfHeight);
            double fov = Double.isFinite(baseFov) ? Math.max(30, Math.min(110, baseFov)) : 70;
            // At maximum GUI scale and wide FOV, a five-ring cluster at the scan rim
            // must still fit within a half turn. This only affects panning, never size.
            double reach = 5 * SQRT3 * pitch + halfHeight * .74;
            focal = Math.max(halfHeight / Math.tan(Math.toRadians(fov * .5)), reach / Math.PI);
        }

        void pan(double yaw, double pitchAngle) {
            panX = -yaw * focal;
            panY = -pitchAngle * focal;
        }

        void locate(Point point) {
            point.x = point.markerX / pitch;
            point.y = point.markerY / pitch;
        }

        private double scale(double x, double y) {
            // Mirror the original convex cap around the flat grid. A zero bend is flat.
            double depth = Math.sqrt(1 + (x * x + y * y) * inverseRadius * inverseRadius);
            return 2 - 1 / (1 + (1 + 620.0 / 920.0) * (depth - 1));
        }
    }

    static final class Slot {

        final Point point;
        final Cell cell;
        final double[] vx = new double[6], vy = new double[6];
        double x, y, size, opacity;
        boolean onScreen;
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

        void project(Surface surface, double offsetX, double offsetY, long now) {
            double flatX = (cell.x + offsetX) * surface.pitch + surface.panX;
            double flatY = (cell.y + offsetY) * surface.pitch + surface.panY;
            onScreen = false;
            // The concave mapping only expands distances from the crosshair.
            if (Math.abs(flatX) > surface.halfWidth + surface.radius
                || Math.abs(flatY) > surface.halfHeight + surface.radius) return;
            double scale = surface.scale(flatX, flatY);
            x = flatX * scale;
            y = flatY * scale;
            double left = x, right = x, top = y, bottom = y;
            for (int i = 0; i < 6; i++) {
                double u = flatX + surface.radius * CORNER_X[i];
                double v = flatY + surface.radius * CORNER_Y[i];
                double factor = surface.scale(u, v);
                vx[i] = u * factor;
                vy[i] = v * factor;
                left = Math.min(left, vx[i]);
                right = Math.max(right, vx[i]);
                top = Math.min(top, vy[i]);
                bottom = Math.max(bottom, vy[i]);
            }
            if (left > surface.halfWidth || right < -surface.halfWidth
                || top > surface.halfHeight
                || bottom < -surface.halfHeight) return;
            // Keep upright icons and text within the projected outline.
            double inner = Double.POSITIVE_INFINITY;
            for (int i = 0, j = 5; i < 6; j = i++) {
                double dx = vx[i] - vx[j], dy = vy[i] - vy[j];
                double distance = (dx * (y - vy[j]) - dy * (x - vx[j])) / Math.hypot(dx, dy);
                inner = Math.min(inner, distance);
            }
            if (!(inner > 0)) return;
            size = inner * 2 / SQRT3;
            double t = progress(now);
            opacity = t * t * (3 - 2 * t);
            onScreen = true;
        }

        boolean underCrosshair() {
            if (!onScreen) return false;
            for (int i = 0, j = 5; i < 6; j = i++) {
                if (vx[j] * vy[i] - vy[j] * vx[i] < 0) return false;
            }
            return true;
        }

        /** Width available for centered, upright text at a given offset below the icon. */
        double span(double offset) {
            double room = Double.POSITIVE_INFINITY;
            for (int i = 0, j = 5; i < 6; j = i++) {
                double dx = vx[i] - vx[j], dy = vy[i] - vy[j];
                double side = dx * (y + offset - vy[j]) - dy * (x - vx[j]);
                if (side <= 0) return 0;
                if (dy != 0) room = Math.min(room, side / Math.abs(dy));
            }
            return 2 * room;
        }
    }

    static int footerY(double halfHeight) {
        // Leave two lines of text above the hotbar even at the largest GUI scale.
        return (int) Math.min(halfHeight * .76, halfHeight - 43);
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
            // On later pages keep all 91 cells within five rings of the new center.
            // Opposite edges of a wide scan could otherwise push tiles past 180 degrees.
            Cell cell = nearestFree(result, p.x - center.x, p.y - center.y, 0, 0, PAGE_SIZE);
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
        return nearestFree(used, x, y, q, r, OFFSETS.size());
    }

    private static Cell nearestFree(List<Slot> used, double x, double y, int q, int r, int count) {
        double dx = x - SQRT3 * (q + r * .5), dy = y - 1.5 * r;
        Cell best = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            Cell c = OFFSETS.get(i);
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
            if (s.exiting || !s.onScreen) continue;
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
