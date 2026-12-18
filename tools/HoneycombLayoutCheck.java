package elinarcurios.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import elinarcurios.client.HoneycombLayout.Cell;
import elinarcurios.client.HoneycombLayout.Point;
import elinarcurios.client.HoneycombLayout.Slot;
import elinarcurios.client.HoneycombLayout.Surface;

/**
 * Run without Minecraft:
 * javac -d build src/main/java/elinarcurios/client/HoneycombLayout.java tools/HoneycombLayoutCheck.java
 * java -cp build elinarcurios.client.HoneycombLayoutCheck
 */
public final class HoneycombLayoutCheck {

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void project(HoneycombLayout layout, Surface surface, long now) {
        for (Slot s : layout.slots)
            s.project(surface, layout.offsetX, layout.offsetY, now);
    }

    // Reference formula from the original concave HUD, before density-based zoom.
    private static double legacy(double x, double y, double halfHeight) {
        double r = 1.15 * halfHeight;
        double cos = r / Math.sqrt(r * r + x * x + y * y);
        return 2 - cos / (1 + (620.0 / 920.0) * (1 - cos));
    }

    private static void projection() {
        long now = 200_000_000L;
        Point p = new Point(1);
        Slot s = new Slot(p, new Cell(0, 0), 0);
        for (int bend : new int[] { 0, 100, 250 }) {
            for (int fov : new int[] { 30, 70, 110 }) {
                Surface surface = new Surface(426, 240, fov, bend, 100);
                for (int i = 0; i <= 60; i++) {
                    p.markerX = i * 3.5;
                    p.markerY = i * -1.85;
                    surface.locate(p);
                    s.project(surface, p.x, p.y, now);
                    check(s.onScreen && s.size > 0 && s.span(0) > 0, "missing tile");
                    check(s.underCrosshair() == (i <= 5), "wrong tile hit");
                    double k = bend == 0 ? 1 : legacy(p.markerX, p.markerY, 24000.0 / bend);
                    check(Math.hypot(s.x - p.markerX * k, s.y - p.markerY * k) < 1e-9, "center projection");
                    for (int j = 0; j < 6; j++) {
                        double angle = Math.toRadians(60 * j - 30);
                        double x = p.markerX + 24 * .965 * Math.cos(angle);
                        double y = p.markerY + 24 * .965 * Math.sin(angle);
                        double factor = bend == 0 ? 1 : legacy(x, y, 24000.0 / bend);
                        check(Math.hypot(s.vx[j] - x * factor, s.vy[j] - y * factor) < 1e-9, "corner projection");
                    }
                }
                surface.pan(Math.PI, 0);
                s.project(surface, 0, 0, now);
                check(!s.onScreen && !s.underCrosshair(), "offscreen slot was selectable");
            }
        }
    }

    private static void sweep(int fps, Surface surface) {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 29; i++) points.add(new Point(i));
        Slot last = null;
        int changes = 0;
        for (int frame = 0; frame < fps * 8; frame++) {
            long now = frame * 1_000_000_000L / fps;
            double x = 10 * Math.sin(frame * 2.0 / fps);
            double y = .45 * Math.sin(frame * 3.0 / fps);
            List<Point> captured = new ArrayList<>();
            List<Slot> retained = new ArrayList<>();
            for (Point p : points) {
                p.x = p.id - 14 - x;
                p.y = ((p.id + 2) % 3 - 1) * .45 - y;
                if (Math.hypot(p.x, p.y) > (p.visible ? 3.64 : 3.52)) continue;
                if (p.visible) retained.add(p.slot);
                captured.add(p);
            }
            layout.scan(captured, now);
            check(Math.abs(layout.offsetX + x) < 1e-9 && Math.abs(layout.offsetY + y) < 1e-9,
                "grid drift or jump when the initial point left the scan");
            for (Slot s : retained) check(s.point.slot == s, "retained point changed slots");
            project(layout, surface, now);
            Slot next = HoneycombLayout.pick(layout.slots, last, 24, true);
            check(next != null && next.point.visible, "picked an outgoing tile");
            if (last != next) changes++;
            last = next;
        }
        check(changes > 10, "sweep did not exercise focus changes");
        double x = last.x, y = last.y;
        layout.lock();
        project(layout, surface, 9_000_000_000L);
        check(layout.slots.contains(last) && last.x == x && last.y == y, "lock moved target");
        layout.clear();
        for (Point p : points) check(!p.visible && p.slot == null, "scan state survived reset");
    }

    private static void boundary(Surface surface) {
        HoneycombLayout layout = new HoneycombLayout();
        Point a = new Point(1), b = new Point(2);
        b.x = 2;
        List<Point> points = new ArrayList<>();
        points.add(a);
        points.add(b);
        layout.scan(points, 0);
        Slot slot = a.slot;
        points.remove(a);
        layout.scan(points, 150_000_000L);
        project(layout, surface, 180_000_000L);
        double opacity = slot.opacity;
        check(HoneycombLayout.pick(layout.slots, slot, 24, true) == b.slot, "retiring tile was selectable");
        points.add(a);
        layout.scan(points, 180_000_000L);
        project(layout, surface, 180_000_000L);
        check(a.slot == slot && Math.abs(slot.opacity - opacity) < 1e-5, "boundary reversal restarted the animation");
        points.clear();
        layout.scan(points, 300_000_000L);
        layout.scan(points, 400_000_000L);
        check(layout.slots.isEmpty() && layout.ordered.isEmpty(), "empty scan left visible tiles");
        a.inFront = true;
        a.x = 3.4;
        points.add(a);
        layout.scan(points, 500_000_000L);
        points.clear();
        a.x = 3.7;
        layout.scan(points, 650_000_000L);
        check(Math.abs(layout.offsetX - a.x) < 1e-9, "last tile stopped at the edge");
        points.add(a);
        a.x = 3.1;
        layout.scan(points, 680_000_000L);
        check(Math.abs(layout.offsetX - a.x) < 1e-9, "last tile drifted after a fast reversal");
    }

    private static void pages() {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 2048; i++) points.add(new Point(i));
        layout.scan(points, 0);
        Slot retained = points.get(1).slot;
        points.remove(0);
        layout.scan(points, 200_000_000L);
        check(points.get(0).slot == retained, "overflow displaced a visible point");
        layout.lock();
        Set<Integer> ids = new HashSet<>();
        for (int start = 0; start < points.size(); start += HoneycombLayout.PAGE_SIZE) {
            List<Slot> page = layout.lockedPage(start / HoneycombLayout.PAGE_SIZE, 210_000_000L);
            Set<String> cells = new HashSet<>();
            check(page.size() == Math.min(HoneycombLayout.PAGE_SIZE, points.size() - start), "wrong page size");
            for (Slot s : page) {
                check(cells.add(s.cell.q + "," + s.cell.r), "duplicate cell");
                check(ids.add(s.point.id) && s.point.id != 0, "duplicate or missing destination");
            }
        }
        check(ids.size() == points.size() && layout.lockedPage(0, 0).contains(retained), "page loss");
    }

    private static long pairs;
    private static boolean separated(Slot a, Slot b) {
        for (int i = 0, j = 5; i < 6; j = i++) {
            double dx = a.vx[i] - a.vx[j], dy = a.vy[i] - a.vy[j];
            boolean outside = true;
            for (int k = 0; k < 6; k++) {
                if (dx * (b.vy[k] - a.vy[j]) >= dy * (b.vx[k] - a.vx[j])) {
                    outside = false;
                    break;
                }
            }
            if (outside) return true;
        }
        return false;
    }

    private static void checkTiles(List<Slot> slots, Surface surface, double yaw, double pitch, double ox, double oy) {
        surface.pan(yaw, pitch);
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            s.project(surface, ox, oy, 200_000_000L);
            if (!s.onScreen) continue;
            check(s.opacity == 1 && s.size > 0, "invisible cell");
            for (int k = 0; k < 6; k++) {
                int next = (k + 1) % 6, after = (k + 2) % 6;
                double dx = s.vx[next] - s.vx[k], dy = s.vy[next] - s.vy[k];
                check(dx * (s.vy[after] - s.vy[k]) > dy * (s.vx[after] - s.vx[k]), "folded face");
            }
            for (int j = 0; j < i; j++) {
                Slot b = slots.get(j);
                if (!b.onScreen) continue;
                check(separated(s, b) || separated(b, s), "overlap in projected polygons");
                pairs++;
            }
        }
    }

    private static void aimAtEveryTile(List<Slot> slots, Surface surface, double ox, double oy) {
        for (Slot target : slots) {
            double yaw = (target.cell.x + ox) * surface.pitch / surface.focal;
            double pitch = (target.cell.y + oy) * surface.pitch / surface.focal;
            check(Math.max(Math.abs(yaw), Math.abs(pitch)) < Math.PI, "outside pan range");
            checkTiles(slots, surface, yaw, pitch, ox, oy);
            check(HoneycombLayout.pick(slots, null, 24, false) == target, "unreachable locked tile");
        }
    }

    private static void density() {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        Surface surface = new Surface(426, 240, 70, 100, 100);
        Point first = new Point(1);
        first.x = 1.4;
        first.y = -.8;
        points.add(first);
        layout.scan(points, 0);
        project(layout, surface, 200_000_000L);
        double[] vx = first.slot.vx.clone(), vy = first.slot.vy.clone();
        for (int i = 2; i <= HoneycombLayout.PAGE_SIZE; i++) {
            points.add(new Point(i));
            layout.scan(points, 300_000_000L);
            project(layout, surface, 500_000_000L);
            check(java.util.Arrays.equals(vx, first.slot.vx) && java.util.Arrays.equals(vy, first.slot.vy),
                "adding a waypoint resized or moved a retained tile");
        }
    }

    private static void denseGrid() {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < 2 * HoneycombLayout.PAGE_SIZE; i++) points.add(new Point(i));
        layout.scan(points, 0);
        layout.lock();
        List<Slot> next = layout.lockedPage(1, 200_000_000L);
        for (int h : new int[] { 120, 180, 270, 540 }) {
            for (int fov : new int[] { 30, 70, 90, 110 }) {
                for (int bend : new int[] { 0, 100, 250 }) {
                    double previous = 0;
                    for (int tile : new int[] { 75, 100, 150 }) {
                        Surface surface = new Surface(h * 16 / 9.0, h, fov, bend, tile);
                        checkTiles(layout.slots, surface, 0, 0, 0, 0);
                        check(layout.slots.get(0).size > previous, "tile size slider ineffective");
                        previous = layout.slots.get(0).size;
                        checkTiles(next, surface, .29, -.48, 0, 0);
                        for (int i = -36; i <= 36; i++) {
                            double dx = i * Math.PI / 36;
                            checkTiles(layout.slots, surface, dx, .8 * Math.sin(dx * 3), 0, 0);
                        }
                        aimAtEveryTile(layout.slots, surface, 0, 0);
                    }
                }
            }
        }
        Slot sample = new Slot(new Point(0), new Cell(1, 0), 0);
        for (int bend = 0; bend <= 250; bend++) {
            for (int tile = 75; tile <= 150; tile++) {
                Surface surface = new Surface(426, 240, 70, bend, tile);
                checkTiles(layout.slots, surface, .23, -.21, 0, 0);
                sample.project(Surface.preview(bend, tile), 0, 0, 200_000_000L);
                check(sample.onScreen, "missing side tile in preview");
                for (int i = 0; i < 6; i++)
                    check(Math.abs(sample.vx[i]) < 90 && Math.abs(sample.vy[i]) < 30, "preview clipped");
            }
        }
        // A full page near the edge of the largest possible scan circle.
        Surface wide = new Surface(160, 120, 110, 250, 150);
        Point edge = new Point(1);
        edge.markerX = 86;
        wide.locate(edge);
        aimAtEveryTile(layout.slots, wide, edge.x, 0);
        aimAtEveryTile(next, wide, 0, 0);
    }

    public static void main(String[] args) {
        projection();
        density();
        for (int percent : new int[] { 0, 100, 250 }) {
            Surface surface = new Surface(426, 240, 70, percent, 100);
            for (int fps : new int[] { 30, 60, 144 }) sweep(fps, surface);
            boundary(surface);
        }
        pages();
        denseGrid();
        System.out.println("PASS legacy concave, flat, density, scan/lock, boundary, paging, " + pairs
            + " separated projected pairs");
    }
}
