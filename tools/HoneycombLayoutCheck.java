package elinarcurios.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import elinarcurios.client.HoneycombLayout.Cell;
import elinarcurios.client.HoneycombLayout.Point;
import elinarcurios.client.HoneycombLayout.Slot;
import elinarcurios.client.HoneycombLayout.Sphere;

/**
 * Run without Minecraft:
 * javac -d build src/main/java/elinarcurios/client/HoneycombLayout.java tools/HoneycombLayoutCheck.java
 * java -cp build elinarcurios.client.HoneycombLayoutCheck
 */
public final class HoneycombLayoutCheck {

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void project(HoneycombLayout layout, Sphere sphere, long now) {
        for (Slot s : layout.slots)
            s.project(sphere, layout.offsetX, layout.offsetY, now);
    }

    private static void projection(Sphere sphere) {
        long now = 200_000_000L;
        Point p = new Point(1);
        Slot s = new Slot(p, new Cell(0, 0), 0);
        for (int i = 0; i <= 100; i++) {
            p.markerX = i * 3.5;
            p.markerY = i * -1.85;
            sphere.locate(p);
            s.project(sphere, p.x, p.y, now);
            check(s.onScreen && Math.hypot(s.x - p.markerX, s.y - p.markerY) < 1e-9, "marker round trip");
            check(s.size > 0 && s.span(0) > 0, "missing icon space");
            if (i == 0 || i > 90) check(s.underCrosshair() == (i == 0), "wrong tile hit");
        }
        for (double angle : new double[] { Math.PI / 2, Math.PI, -Math.PI }) {
            sphere.turn(angle, 0);
            s.project(sphere, 0, 0, now);
            check(!s.onScreen && !s.underCrosshair(), "rear slot wrapped into view");
            check(HoneycombLayout.pick(java.util.Collections.singletonList(s), null, 24, true) == null,
                "offscreen slot was selectable");
        }
        sphere.turn(0, 0);
    }

    private static void sweep(int fps, Sphere sphere) {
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
            project(layout, sphere, now);
            Slot next = HoneycombLayout.pick(layout.slots, last, 24, true);
            check(next != null && next.point.visible, "picked an outgoing tile");
            if (last != next) changes++;
            last = next;
        }
        check(changes > 10, "sweep did not exercise focus changes");
        double x = last.x, y = last.y;
        layout.lock();
        project(layout, sphere, 9_000_000_000L);
        check(layout.slots.contains(last) && last.x == x && last.y == y, "lock moved target");
        layout.clear();
        for (Point p : points) check(!p.visible && p.slot == null, "scan state survived reset");
    }

    private static void boundary(Sphere sphere) {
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
        project(layout, sphere, 180_000_000L);
        double opacity = slot.opacity;
        check(HoneycombLayout.pick(layout.slots, slot, 24, true) == b.slot, "retiring tile was selectable");
        points.add(a);
        layout.scan(points, 180_000_000L);
        project(layout, sphere, 180_000_000L);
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

    private static long pairs, edges;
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

    private static void checkTiles(List<Slot> slots, Sphere sphere, double yaw, double pitch, double ox, double oy) {
        sphere.turn(yaw, pitch);
        for (int i = 0; i < slots.size(); i++) {
            Slot s = slots.get(i);
            s.project(sphere, ox, oy, 200_000_000L);
            if (!s.onScreen) continue;
            check(s.opacity == 1 && s.size > 0, "invisible cell");
            for (int k = 0; k < 6; k++) {
                int next = (k + 1) % 6, after = (k + 2) % 6;
                double dx = s.vx[next] - s.vx[k], dy = s.vy[next] - s.vy[k];
                check(dx * (s.vy[after] - s.vy[k]) > dy * (s.vx[after] - s.vx[k]), "folded face");
                check(Math.abs(s.corners[k].dot(s.corners[k]) - 1) < 1e-10, "corner off sphere");
                for (int end = 0; end <= 1; end++) {
                    double gap = 2 * sphere.radius * Math.asin(s.normals[k].dot(s.corners[(k + end) % 6]));
                    check(Math.abs(gap - .06) < 1e-9, "surface gap changed");
                }
                edges++;
            }
            for (int j = 0; j < i; j++) {
                Slot b = slots.get(j);
                if (!b.onScreen) continue;
                check(separated(s, b) || separated(b, s), "overlap in projected polygons");
                pairs++;
            }
        }
    }

    private static void aimAtEveryTile(List<Slot> slots, Sphere sphere, double ox, double oy) {
        checkTiles(slots, sphere, 0, 0, ox, oy);
        for (Slot target : slots) {
            double yaw = Math.atan2(target.center.x, target.center.z);
            double pitch = Math.asin(target.center.y);
            double original = target.corners[1].dot(target.corners[4]);
            checkTiles(slots, sphere, yaw, pitch, ox, oy);
            check(original == target.corners[1].dot(target.corners[4]), "camera moved the mesh");
            check(HoneycombLayout.pick(slots, null, 24, false) == target, "unreachable locked tile");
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
                for (int diameter : new int[] { 75, 100, 150 }) {
                    double previous = 0;
                    for (int tile : new int[] { 75, 100, 150 }) {
                        Sphere sphere = new Sphere(h * 16 / 9.0, h, fov, diameter, tile);
                        checkTiles(layout.slots, sphere, 0, 0, 0, 0);
                        check(layout.slots.get(0).size > previous, "tile size slider ineffective");
                        previous = layout.slots.get(0).size;
                        checkTiles(next, sphere, .29, -.48, 0, 0);
                        for (int i = -36; i <= 36; i++) {
                            double dx = i * Math.PI / 36;
                            checkTiles(layout.slots, sphere, dx, .8 * Math.sin(dx * 3), 0, 0);
                        }
                        aimAtEveryTile(layout.slots, sphere, 0, 0);
                    }
                }
            }
        }
        for (int diameter = 75; diameter <= 150; diameter++) {
            for (int tile = 75; tile <= 150; tile++) {
                Sphere sphere = new Sphere(426, 240, 70, diameter, tile);
                checkTiles(layout.slots, sphere, .23, -.21, 0, 0);
            }
        }
        // A full page near the edge of the largest possible scan circle.
        Sphere wide = new Sphere(160, 120, 110, 75, 150);
        Point edge = new Point(1);
        edge.markerX = 86;
        wide.locate(edge);
        aimAtEveryTile(layout.slots, wide, edge.x, 0);
        aimAtEveryTile(next, wide, 0, 0);
    }

    public static void main(String[] args) {
        for (int percent : new int[] { 75, 100, 150 }) {
            Sphere sphere = new Sphere(426, 240, 70, percent, 100);
            projection(sphere);
            for (int fps : new int[] { 30, 60, 144 }) sweep(fps, sphere);
            boundary(sphere);
        }
        pages();
        denseGrid();
        System.out.println("PASS sphere, scan/lock, boundary, paging, " + pairs
            + " separated projected pairs and " + edges + " fixed surface insets");
    }
}
