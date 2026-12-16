package elinarcurios.client;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.texture.DynamicTexture;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

/** The stored tooltip is readable text. Only this signature gets the custom wordmark. */
public final class TooltipSignature {

    private static final String PREFIX = "添加模组：";
    static final String NAME = "天玄造物 ElinarCurios";
    private static final String TEXT = PREFIX + NAME;
    public static final String LINE = "\u00a7r\u00a7f" + TEXT;

    private static final int HEIGHT = 8;
    private static final int GAP = 1;
    private static final float[] BASE_STOPS = { 0, .31f, .42f, .60f, 1 };
    private static final int[] BASE_COLORS = { 0x91BDD6, 0xE7EDF0, 0xE3A8C6, 0xC4ADD9, 0x91BDD6 };

    private TooltipSignature() {}

    public static boolean matches(String text) {
        if (text == null || text.length() < TEXT.length()) return false;
        int start = 0;
        while (start + 1 < text.length() && text.charAt(start) == '\u00a7') start += 2;
        if (!text.startsWith(TEXT, start)) return false;
        int end = start + TEXT.length();
        while (end + 1 < text.length() && text.charAt(end) == '\u00a7') end += 2;
        return end == text.length();
    }

    /** Load the bundled outline only after the first signature is actually measured. */
    private static final class Wordmark {

        static final GlyphVector GLYPHS = readGlyphs();
        static final Shape OUTLINE = GLYPHS == null ? null : GLYPHS.getOutline();
        static final Rectangle2D BOUNDS = OUTLINE == null ? null : OUTLINE.getBounds2D();
        static final int WIDTH = BOUNDS == null ? 0 : (int) Math.ceil(BOUNDS.getWidth() * HEIGHT / BOUNDS.getHeight());
        static final Band[] FRAMES = new Band[48];
        static DynamicTexture texture;
        static int scale;

        static {
            for (int i = 0; i < FRAMES.length; i++) FRAMES[i] = new Band(i);
        }

        private static GlyphVector readGlyphs() {
            try (InputStream in = TooltipSignature.class
                .getResourceAsStream("/assets/elinarcurios/font/signature.ttf")) {
                if (in == null) throw new IOException("Missing signature.ttf");
                Font font = Font.createFont(Font.TRUETYPE_FONT, in)
                    .deriveFont(100f);
                return font.createGlyphVector(new FontRenderContext(null, true, true), NAME);
            } catch (IOException | FontFormatException e) {
                LogManager.getLogger("ElinarCurios")
                    .warn("Could not load the tooltip wordmark", e);
                return null;
            }
        }

        static float boundary(int index) {
            if (index <= 0) return 0;
            if (index >= NAME.length()) return 1;
            double x = GLYPHS.getGlyphPosition(index)
                .getX() - BOUNDS.getX();
            return (float) (x * HEIGHT / BOUNDS.getHeight() / WIDTH);
        }

        static void bind(int requestedScale) {
            if (texture == null || scale != requestedScale) {
                BufferedImage image = new BufferedImage(
                    WIDTH * requestedScale,
                    HEIGHT * requestedScale,
                    BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = image.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    double factor = image.getHeight() / BOUNDS.getHeight();
                    g.scale(factor, factor);
                    g.translate(-BOUNDS.getX(), -BOUNDS.getY());
                    g.setColor(Color.WHITE);
                    g.fill(OUTLINE);
                } finally {
                    g.dispose();
                }
                DynamicTexture next = new DynamicTexture(image);
                if (texture != null) texture.deleteGlTexture();
                texture = next;
                scale = requestedScale;
            }
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture.getGlTextureId());
        }
    }

    public static int width(FontRenderer font) {
        return font.getStringWidth(PREFIX) + GAP
            + (Wordmark.OUTLINE == null ? font.getStringWidth(NAME) : Wordmark.WIDTH);
    }

    static int titleWidth() {
        return Wordmark.WIDTH;
    }

    /** Use the same texture as the tooltip. Search coordinates come from its glyphs, not vanilla font widths. */
    static void drawTitle(int x, int y, String query) {
        drawName(x, y, 255, true);
        if (query.isEmpty()) return;
        int match = NAME.toLowerCase(Locale.ROOT)
            .indexOf(query.toLowerCase(Locale.ROOT));
        if (match < 0) return;
        float from = Wordmark.boundary(match);
        float to = Wordmark.boundary(match + query.length());
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glColor4ub((byte) 0xDF, (byte) 0xD4, (byte) 0x07, (byte) 255);
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        column(x, y, from);
        column(x, y, to);
        GL11.glEnd();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        Wordmark.bind(Wordmark.scale);
        GL11.glColor4ub((byte) 64, (byte) 64, (byte) 64, (byte) 255);
        GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
        column(x, y, from);
        column(x, y, to);
        GL11.glEnd();
    }

    public static int draw(FontRenderer font, int x, int y, int color, boolean shadow) {
        int alpha = (color & 0xFC000000) == 0 ? 255 : color >>> 24;
        int white = (alpha << 24) | 0xFFFFFF;
        font.drawString(PREFIX, x, y, white, shadow);
        int left = x + font.getStringWidth(PREFIX) + GAP;
        if (Wordmark.OUTLINE == null) return font.drawString(NAME, left, y, white, shadow);
        drawName(left, y, alpha, shadow);
        return left + Wordmark.WIDTH;
    }

    private static void drawName(int left, int y, int alpha, boolean shadow) {
        Minecraft mc = Minecraft.getMinecraft();
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT);
        try {
            Wordmark.bind(scale);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            if (shadow) {
                float offset = (float) Math.max(1, Math.round(scale * .5f)) / scale;
                GL11.glColor4ub((byte) 0x21, (byte) 0x1C, (byte) 0x2B, (byte) alpha);
                GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
                column(left + offset, y + offset, 0);
                column(left + offset, y + offset, 1);
                GL11.glEnd();
            }
            Band band = Wordmark.FRAMES[(int) ((Minecraft.getSystemTime() / 100L) % Wordmark.FRAMES.length)];
            GL11.glBegin(GL11.GL_TRIANGLE_STRIP);
            for (int i = 0; i < band.stops.length; i++) {
                int rgb = band.colors[i];
                GL11.glColor4ub((byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb, (byte) alpha);
                column(left, y, band.stops[i]);
            }
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void column(float left, float top, float u) {
        float x = left + Wordmark.WIDTH * u;
        GL11.glTexCoord2f(u, 0);
        GL11.glVertex2f(x, top);
        GL11.glTexCoord2f(u, 1);
        GL11.glVertex2f(x, top + HEIGHT);
    }

    /** Fixed colour stops plus a narrow moving highlight, all interpolated by the GPU. */
    private static final class Band {

        final float[] stops = Arrays.copyOf(BASE_STOPS, BASE_STOPS.length + 5);
        final int[] colors = new int[stops.length];

        Band(int frame) {
            float center = -.16f + 1.32f * frame / 48f;
            float[] offsets = { -.14f, -.0616f, 0, .0616f, .14f };
            for (int i = 0; i < offsets.length; i++) {
                stops[BASE_STOPS.length + i] = Math.max(0, Math.min(1, center + offsets[i]));
            }
            Arrays.sort(stops);
            int segment = 1;
            for (int i = 0; i < stops.length; i++) {
                float u = stops[i];
                while (u > BASE_STOPS[segment]) segment++;
                float t = (u - BASE_STOPS[segment - 1]) / (BASE_STOPS[segment] - BASE_STOPS[segment - 1]);
                int base = mix(BASE_COLORS[segment - 1], BASE_COLORS[segment], t);
                float distance = Math.abs(u - center) / .14f;
                float light = distance < .44f ? .94f - .78f * distance / .44f : .16f * Math.max(0, 1 - distance) / .56f;
                colors[i] = mix(base, 0xFFF7FE, light);
            }
        }
    }

    static int mix(int a, int b, float t) {
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int first = (a >> shift) & 255;
            rgb |= Math.round(first + (((b >> shift) & 255) - first) * t) << shift;
        }
        return rgb;
    }
}
