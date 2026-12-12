package elinarcurios.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    private static void project(HoneycombLayout layout, long now) {
        for (Slot s : layout.slots) s.project(24, layout.offsetX * 24, layout.offsetY * 24, 276, now);
    }

    private static void sweep(int fps) {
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
            project(layout, now);
            Slot next = HoneycombLayout.pick(layout.slots, last, 24, true);
            check(next != null && next.point.visible, "picked an outgoing tile");
            if (last != next) changes++;
            last = next;
        }
        check(changes > 10, "sweep did not exercise focus changes");
        double x = last.x, y = last.y;
        layout.lock();
        project(layout, 9_000_000_000L);
        check(layout.slots.contains(last) && last.x == x && last.y == y, "lock moved target");
        layout.clear();
        for (Point p : points) check(!p.visible && p.slot == null, "scan state survived reset");
    }

    private static void boundary() {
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
        project(layout, 180_000_000L);
        double size = slot.size;
        check(HoneycombLayout.pick(layout.slots, slot, 24, true) == b.slot, "retiring tile was selectable");
        points.add(a);
        layout.scan(points, 180_000_000L);
        project(layout, 180_000_000L);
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

    public static void main(String[] args) {
        for (int fps : new int[] { 30, 60, 144 }) sweep(fps);
        boundary();
        pages();
        System.out.println("PASS honeycomb movement, boundary reversal, lock, reset and overflow pages");
    }
}
