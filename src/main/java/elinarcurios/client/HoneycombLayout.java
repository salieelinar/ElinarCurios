package elinarcurios.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Persistent axial grid wrapped onto an eye-centered spherical screen. */
final class HoneycombLayout {

    static final int PAGE_SIZE = 91;
    private static final double SQRT3 = Math.sqrt(3);
    private static final double GAP = .06; // surface distance between neighboring edges, in grid units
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
        double x, y, distance2;
        double markerX, markerY;
        boolean visible, inFront;
        Slot slot;

        Point(int id) {
            this.id = id;
        }
    }

    /** Eye-centered sphere. All distances on the grid use the same unit hexagon, at every radius. */
    static final class Sphere {

        final double halfWidth, halfHeight, focal, radius, pitch, inset;
        private double cosYaw = 1, sinYaw, cosPitch = 1, sinPitch;

        Sphere(double halfWidth, double halfHeight, double baseFov, double diameterPercent, double tilePercent) {
            this.halfWidth = halfWidth;
            this.halfHeight = halfHeight;
            double fov = Double.isFinite(baseFov) ? Math.max(30, Math.min(110, baseFov)) : 70;
            focal = halfHeight / Math.tan(Math.toRadians(fov * .5));
            // At 100%, one grid unit spans about four degrees. The spacing includes a
            // constant surface gap, so neither control scales the seam.
            radius = Math.max(75, Math.min(150, diameterPercent)) / 7;
            double tile = Math.max(75, Math.min(150, tilePercent)) / 100;
            pitch = tile * (1 - GAP / SQRT3) + GAP / SQRT3;
            inset = Math.sin(GAP * .5 / radius);
        }

        void turn(double yaw, double pitch) {
            cosYaw = Math.cos(yaw);
            sinYaw = Math.sin(yaw);
            cosPitch = Math.cos(pitch);
            sinPitch = Math.sin(pitch);
        }

        void locate(Point point) {
            // Inverse Lambert azimuthal equal-area map for a world marker in front of the eye.
            double d = Math.hypot(point.markerX, point.markerY);
            double scale = d == 0 ? 0 : 2 * radius * Math.sin(.5 * Math.atan2(d, focal)) / (d * pitch);
            point.x = point.markerX * scale;
            point.y = point.markerY * scale;
        }

        private void ray(double x, double y, Vec out) {
            double u = x * pitch / radius, v = y * pitch / radius, d2 = u * u + v * v;
            // Equal area keeps the hexagons the same nominal size across the forward cap.
            // Continue past the equator at its arc speed for very dense, off-axis groups.
            if (d2 <= 2) {
                double scale = Math.sqrt(1 - .25 * d2);
                out.set(u * scale, v * scale, 1 - .5 * d2);
            } else {
                double d = Math.sqrt(d2);
                double arc = Math.PI / 2 + Math.sqrt(2) * (d - Math.sqrt(2));
                double scale = Math.sin(arc) / d;
                out.set(u * scale, v * scale, Math.cos(arc));
            }
        }

        private boolean project(Vec p, Vec out) {
            double z = sinYaw * p.x + cosYaw * p.z;
            double depth = sinPitch * p.y + cosPitch * z;
            if (depth <= .001) return false;
            double scale = focal / depth;
            out.set((cosYaw * p.x - sinYaw * p.z) * scale, (cosPitch * p.y - sinPitch * z) * scale, depth);
            return true;
        }
    }

    /** Reused for the mesh and the view transform without per-frame vertex allocations. */
    static final class Vec {

        double x, y, z;

        void set(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void normal(Vec a, Vec b) {
            double u = a.y * b.z - a.z * b.y, v = a.z * b.x - a.x * b.z, w = a.x * b.y - a.y * b.x;
            double scale = 1 / Math.sqrt(u * u + v * v + w * w);
            set(u * scale, v * scale, w * scale);
        }

        double dot(Vec b) {
            return x * b.x + y * b.y + z * b.z;
        }

        // Intersect the two inset edge planes with the sphere, on this corner's side.
        void inset(Vec a, Vec b, double distance) {
            double k = distance / (1 + a.dot(b));
            double scale = Math.sqrt(1 - 2 * k * distance);
            set(x * scale + (a.x + b.x) * k, y * scale + (a.y + b.y) * k, z * scale + (a.z + b.z) * k);
        }
    }

    static final class Slot {

        final Point point;
        final Cell cell;
        final double[] vx = new double[6], vy = new double[6];
        final Vec center = new Vec();
        final Vec[] corners = new Vec[6], normals = new Vec[6];
        private final Vec view = new Vec();
        private double meshX, meshY, meshRadius, meshPitch;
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
            for (int i = 0; i < 6; i++) {
                corners[i] = new Vec();
                normals[i] = new Vec();
            }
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

        private void mesh(Sphere sphere, double u, double v) {
            if (u == meshX && v == meshY && meshRadius == sphere.radius && meshPitch == sphere.pitch) return;
            meshX = u;
            meshY = v;
            meshRadius = sphere.radius;
            meshPitch = sphere.pitch;
            sphere.ray(u, v, center);
            // Adjacent hexagons start with identical endpoints and opposite inward normals.
            for (int i = 0; i < 6; i++) sphere.ray(u + CORNER_X[i], v + CORNER_Y[i], corners[i]);
            for (int i = 0; i < 6; i++) normals[i].normal(corners[i], corners[(i + 1) % 6]);
            for (int i = 0; i < 6; i++) corners[i].inset(normals[(i + 5) % 6], normals[i], sphere.inset);
        }

        void project(Sphere sphere, double offsetX, double offsetY, long now) {
            mesh(sphere, cell.x + offsetX, cell.y + offsetY);
            onScreen = false;
            if (!sphere.project(center, view)) return;
            x = view.x;
            y = view.y;
            double left = x, right = x, top = y, bottom = y;
            for (int i = 0; i < 6; i++) {
                if (!sphere.project(corners[i], view)) return;
                vx[i] = view.x;
                vy[i] = view.y;
                left = Math.min(left, view.x);
                right = Math.max(right, view.x);
                top = Math.min(top, view.y);
                bottom = Math.max(bottom, view.y);
            }
            if (left > sphere.halfWidth || right < -sphere.halfWidth
                || top > sphere.halfHeight
                || bottom < -sphere.halfHeight) return;
            // Fit a circular content area inside even a skewed tile. Borders follow the sphere,
            // while icons and text remain upright.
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
