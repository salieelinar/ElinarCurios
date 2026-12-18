package elinarcurios.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import elinarcurios.client.HoneycombLayout.Cell;
import elinarcurios.client.HoneycombLayout.Point;
import elinarcurios.client.HoneycombLayout.Slot;

/**
 * Run without Minecraft:
 * javac -d build src/main/java/elinarcurios/client/HoneycombLayout.java tools/HoneycombLayoutCheck.java
 * java -cp build elinarcurios.client.HoneycombLayoutCheck
 */
public final class HoneycombLayoutCheck {

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void project(HoneycombLayout layout, double curvature, long now) {
        for (Slot s : layout.slots) s.project(24, layout.offsetX * 24, layout.offsetY * 24, curvature / 276, now);
    }

    private static void projection(double curvature) {
        Slot s = new Slot(new Point(1), new Cell(0, 0), 0);
        long now = 200_000_000L;
        s.project(24, 0, 0, curvature / 276, now);
        check(s.x == 0 && s.y == 0 && s.size == 24 && s.underCrosshair(), "center moved or changed size");
        check(curvature == 0 ? s.vy[2] == 24 * .965 : s.vy[2] > 24 * .965, "corners bent the wrong way");

        double previous = 0;
        for (int i = 1; i <= 100; i++) {
            double distance = i * 12;
            s.project(24, distance * .6, -distance * .8, curvature / 276, now);
            double projected = Math.hypot(s.x, s.y);
            check(projected > previous && projected < 2 * distance, "folded or unbounded projection");
            check(s.spanAt(s.y) > 0, "tile lost its caption area");
            if (curvature == 0) check(Math.abs(projected - distance) < 1e-9, "zero curvature was not flat");
            if (curvature == 1) {
                double cos = 276 / Math.hypot(276, distance);
                double expected = distance * (2 - cos / (1 + (620.0 / 920.0) * (1 - cos)));
                check(Math.abs(projected - expected) < 1e-9, "70 degree projection changed");
            }
            check(s.underCrosshair() == (i == 1), "wrong tile hit");
            previous = projected;
        }
    }

    private static void sweep(int fps, double curvature) {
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
            project(layout, curvature, now);
            Slot next = HoneycombLayout.pick(layout.slots, last, 24, true);
            check(next != null && next.point.visible, "picked an outgoing tile");
            if (last != next) changes++;
            last = next;
        }
        check(changes > 10, "sweep did not exercise focus changes");
        double x = last.x, y = last.y;
        layout.lock();
        project(layout, curvature, 9_000_000_000L);
        check(layout.slots.contains(last) && last.x == x && last.y == y, "lock moved target");
        layout.clear();
        for (Point p : points) check(!p.visible && p.slot == null, "scan state survived reset");
    }

    private static void boundary(double curvature) {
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
        project(layout, curvature, 180_000_000L);
        double size = slot.size;
        check(HoneycombLayout.pick(layout.slots, slot, 24, true) == b.slot, "retiring tile was selectable");
        points.add(a);
        layout.scan(points, 180_000_000L);
        project(layout, curvature, 180_000_000L);
        check(a.slot == slot && Math.abs(slot.size - size) < 1e-5, "boundary reversal restarted the animation");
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

    private static void denseGrid(double curvature) {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        for (int i = 0; i < HoneycombLayout.PAGE_SIZE; i++) points.add(new Point(i));
        layout.scan(points, 0);
        long now = 200_000_000L;
        for (int halfHeight : new int[] { 120, 180, 240, 540 }) {
            double radius = Math.max(18, halfHeight * .1);
            int footer = HoneycombLayout.footerY(halfHeight);
            double inverse = HoneycombLayout.inverseRadius(halfHeight, curvature);
            double zoom = layout.zoom(layout.slots, radius, halfHeight, curvature, now);
            check(zoom > 0 && zoom < 1, "full page did not shrink");
            for (Slot s : layout.slots) {
                s.project(radius * zoom, 0, 0, inverse, now);
                for (double y : s.vy) check(Math.abs(y) < footer, "full page covered the travel hint");
            }
            check(HoneycombLayout.pick(layout.slots, null, radius * zoom, false) == points.get(0).slot,
                "zoom moved the center target");
            for (Slot target : layout.slots) {
                double r = radius * zoom;
                for (Slot s : layout.slots)
                    s.project(r, -target.cell.x * r, -target.cell.y * r, inverse, now);
                check(HoneycombLayout.pick(layout.slots, null, r, false) == target, "unreachable locked tile");
            }
        }
    }

    private static void partialRings(double curvature) {
        HoneycombLayout layout = new HoneycombLayout();
        List<Point> points = new ArrayList<>();
        for (int n = 1; n <= HoneycombLayout.PAGE_SIZE; n++) {
            Point point = new Point(n);
            point.x = 1.5;
            point.y = 1;
            points.add(point);
            layout.scan(points, 0);
            for (int h : new int[] { 120, 270, 540 }) {
                double radius = Math.max(18, h * .1);
                long now = 200_000_000L;
                double r = radius * layout.zoom(layout.slots, radius, h, curvature, now);
                check(r > 0 && r <= radius, "invalid partial ring scale");
                for (Slot s : layout.slots) {
                    s.project(r, layout.offsetX * r, layout.offsetY * r, HoneycombLayout.inverseRadius(h, curvature), now);
                    for (double y : s.vy) check(Math.abs(y) <= HoneycombLayout.footerY(h) - 4,
                        "partial ring covered hint at count " + n);
                }
            }
        }
    }

    private static void fov() {
        check(HoneycombLayout.autoCurvature(70) == 1, "default FOV changed");
        check(HoneycombLayout.autoCurvature(Double.NaN) == 1, "invalid FOV fallback");
        double previous = 0;
        for (int degrees = 30; degrees <= 110; degrees++) {
            double curvature = HoneycombLayout.autoCurvature(degrees);
            check(curvature > previous && curvature < 2.5, "auto mode out of range");
            double focal = 270 / Math.tan(Math.toRadians(degrees / 2.0));
            double ratio = focal * HoneycombLayout.inverseRadius(270, curvature);
            check(Math.abs(ratio - 1 / (1.15 * Math.tan(Math.toRadians(35)))) < 1e-9, "FOV mismatch");
            previous = curvature;
        }
    }

    public static void main(String[] args) {
        fov();
        for (double curvature : new double[] { 0, HoneycombLayout.autoCurvature(30), 1,
            HoneycombLayout.autoCurvature(90), HoneycombLayout.autoCurvature(110), 2.5 }) {
            projection(curvature);
            for (int fps : new int[] { 30, 60, 144 }) sweep(fps, curvature);
            boundary(curvature);
            denseGrid(curvature);
            partialRings(curvature);
        }
        pages();
        System.out.println("PASS base FOV, 0-250% curvature, movement, boundary reversal, lock, dense and overflow pages");
    }
}
