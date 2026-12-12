package elinarcurios.client;

import java.awt.geom.Path2D;

import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

/** Rounded annular sector. All distances, including the side inset, are in GUI pixels. */
final class WheelTile {

    private static final int CORNER_STEPS = 5;
    final int inner, outer;
    final double start, end, gap;
    private final double[] rim, face;
    private final Path2D.Double outline = new Path2D.Double();

    WheelTile(int inner, int outer, double start, double end, double gap) {
        this.inner = inner;
        this.outer = outer;
        this.start = start;
        this.end = end;
        this.gap = gap;
        double span = Math.toRadians(end - start);
        double room = Math.min((outer - inner) / 2.0, inner * Math.sin(span / 2));
        double inset = Math.min(gap / 2, room * .35);
        double corner = Math.min(gap * 1.35, (room - inset) * .55);
        double bevel = Math.min(gap * .48, corner * .65);
        int steps = Math.max(4, (int) Math.ceil(span * Math.sqrt(outer)));
        rim = contour(inset, corner, span, steps);
        face = contour(inset + bevel, corner - bevel, span, steps);
        outline.moveTo(rim[0], rim[1]);
        for (int k = 4; k < rim.length; k += 4) outline.lineTo(rim[k], rim[k + 1]);
        for (int k = rim.length - 2; k >= 2; k -= 4) outline.lineTo(rim[k], rim[k + 1]);
        outline.closePath();
    }

    boolean contains(double x, double y) {
        return outline.contains(x, y);
    }

    // Each sample pairs the inner and outer edge, so the concave sector can be drawn as a strip.
    private double[] contour(double inset, double corner, double span, int steps) {
        int last = steps + 2 * CORNER_STEPS;
        double[] points = new double[(last + 1) * 4];
        for (int edge = 0; edge < 2; edge++) {
            double radius = edge == 0 ? inner + inset : outer - inset;
            double centerRadius = edge == 0 ? radius + corner : radius - corner;
            double cy = inset + corner;
            double cx = Math.sqrt(centerRadius * centerRadius - cy * cy);
            double tangent = Math.atan2(cy, cx);
            double sweep = tangent + (edge == 0 ? -Math.PI / 2 : Math.PI / 2);
            for (int j = 0; j <= CORNER_STEPS; j++) {
                double angle = -Math.PI / 2 + sweep * j / CORNER_STEPS;
                double x = cx + corner * Math.cos(angle), y = cy + corner * Math.sin(angle);
                point(points, j, edge, x, y, Math.toRadians(start));
                point(points, last - j, edge, x, -y, Math.toRadians(end));
            }
            for (int j = 1; j < steps; j++) {
                double angle = Math.toRadians(start) + tangent + (span - 2 * tangent) * j / steps;
                point(points, CORNER_STEPS + j, edge, radius, 0, angle);
            }
        }
        return points;
    }

    private static void point(double[] points, int sample, int edge, double x, double y, double angle) {
        int k = sample * 4 + edge * 2;
        points[k] = x * Math.cos(angle) - y * Math.sin(angle);
        points[k + 1] = x * Math.sin(angle) + y * Math.cos(angle);
    }

    void draw(int x, int y, int surface, int light, int shadow) {
        Tessellator t = Tessellator.instance;
        t.startDrawing(GL11.GL_TRIANGLE_STRIP);
        t.setColorRGBA_I(surface, 238);
        for (int k = 0; k < face.length; k += 2) t.addVertex(x + face[k], y + face[k + 1], 0);
        t.draw();

        t.startDrawingQuads();
        for (int k = 4; k < rim.length; k += 4) {
            bevel(t, x, y, k - 4, k, light, shadow);
            bevel(t, x, y, k + 2, k - 2, light, shadow);
        }
        bevel(t, x, y, 2, 0, light, shadow);
        bevel(t, x, y, rim.length - 4, rim.length - 2, light, shadow);
        t.draw();
    }

    private void bevel(Tessellator t, int x, int y, int a, int b, int light, int shadow) {
        // Upper-left facing bevels catch the light; the opposite edge stays in shade.
        double dx = rim[b] - rim[a], dy = rim[b + 1] - rim[a + 1];
        double length = Math.max(.0001, Math.hypot(dx, dy));
        float brightness = (float) (.5 + (dx - dy) * -.35 / length);
        t.setColorRGBA_I(GuiWaypointWheel.mix(shadow, light, brightness), 248);
        t.addVertex(x + rim[a], y + rim[a + 1], 0);
        t.addVertex(x + rim[b], y + rim[b + 1], 0);
        t.addVertex(x + face[b], y + face[b + 1], 0);
        t.addVertex(x + face[a], y + face[a + 1], 0);
    }
}
