package elinarcurios.client;

import java.util.Arrays;
import java.util.List;

import net.minecraft.client.resources.I18n;

import org.lwjgl.opengl.GL11;

import elinarcurios.client.HoneycombLayout.Cell;
import elinarcurios.client.HoneycombLayout.Point;
import elinarcurios.client.HoneycombLayout.Slot;
import elinarcurios.client.HoneycombLayout.Surface;

/** Stable wool metadata order. Each accent has a darker fill to keep the labels readable. */
public enum HoneycombStyle {

    WHITE("white", 0xF4F6FA, 0x586476, 0x736246),
    ORANGE("orange", 0xFFA046, 0x673510, 0x884919),
    MAGENTA("magenta", 0xE06ADA, 0x562151, 0x793453),
    LIGHT_BLUE("lightBlue", 0x76CDFF, 0x184568, 0x385D77),
    YELLOW("yellow", 0xFFE761, 0x645413, 0x854910),
    LIME("lime", 0xA0E45B, 0x344F12, 0x596422),
    PINK("pink", 0xFFA7C4, 0x6C304D, 0x88465A),
    GRAY("gray", 0x798391, 0x222935, 0x4D402F),
    LIGHT_GRAY("silver", 0xBDC5D0, 0x434C55, 0x64553E),
    CYAN("cyan", 0x3DC2D9, 0x091F29, 0x453617),
    PURPLE("purple", 0xAF83FF, 0x40226A, 0x623973),
    BLUE("blue", 0x5989FF, 0x122E65, 0x344882),
    BROWN("brown", 0xBF8862, 0x432A1F, 0x694123),
    GREEN("green", 0x54C183, 0x10432A, 0x345E32),
    RED("red", 0xFF6265, 0x681A25, 0x913328),
    BLACK("black", 0x262A32, 0x040609, 0x332817);

    private static final HoneycombStyle[] PALETTE = values();
    private final String dye;
    public final int accent;
    private final int fill, selectedFill;

    HoneycombStyle(String dye, int accent, int fill, int selectedFill) {
        this.dye = dye;
        this.accent = accent;
        this.fill = fill;
        this.selectedFill = selectedFill;
    }

    public static HoneycombStyle get(int id) {
        return CYAN.resolve(id);
    }

    HoneycombStyle resolve(int override) {
        return override >= 0 && override < PALETTE.length ? PALETTE[override] : this;
    }

    public String label() {
        return I18n.format("item.fireworksCharge." + dye);
    }

    void draw(List<Slot> slots, Slot target, int transparency) {
        // Vanilla's alpha threshold would otherwise discard the last ten percent of the slider.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        try {
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            float alpha = (100 - transparency) / 100F;
            for (Slot s : slots) if (s != target) drawCell(s, false, alpha);
            if (target != null) drawCell(target, true, alpha);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void drawCell(Slot slot, boolean hot, float alpha) {
        if (!slot.onScreen || slot.opacity <= 0) return;
        float opacity = (float) slot.opacity;
        HoneycombStyle style = resolve(slot.point.hudColor);
        if (alpha > 0) polygon(slot, GL11.GL_POLYGON, hot ? style.selectedFill : style.fill, alpha * opacity);
        polygon(slot, GL11.GL_LINE_LOOP, hot ? 0xFFCA52 : style.accent, (hot ? 1F : .9F) * opacity);
    }

    private static void polygon(Slot slot, int mode, int rgb, float alpha) {
        GL11.glColor4f((rgb >> 16) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, alpha);
        GL11.glBegin(mode);
        for (int i = 0; i < 6; i++) GL11.glVertex2d(slot.vx[i], slot.vy[i]);
        GL11.glEnd();
    }

    private static final class Preview {

        static final WaypointIcons ICONS = new WaypointIcons();
        static final List<Slot> SAMPLES = samples();

        static List<Slot> samples() {
            Slot[] slots = new Slot[3];
            for (int i = 0; i < slots.length; i++) slots[i] = new Slot(new Point(i), new Cell(i - 1, 0), 0);
            return Arrays.asList(slots);
        }
    }

    /** Same projection, fill, border and icon atlas as the in-world HUD. */
    public void preview(int x, int y, int transparency, int bend, int tileSize) {
        List<Slot> slots = Preview.SAMPLES;
        Surface surface = Surface.preview(bend, tileSize);
        for (Slot slot : slots) slot.project(surface, 0, 0, 200_000_000L);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(x, y, 0);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            // Run a selected tether behind two cells to show how the fill masks it.
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glColor4f(1, .8f, .36f, .85f);
            GL11.glBegin(GL11.GL_LINES);
            GL11.glVertex2d(-80, 22);
            GL11.glVertex2d(0, 0);
            GL11.glEnd();
            GL11.glColor4f(.38f, .9f, 1, .8f);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2d(-83, 22);
            GL11.glVertex2d(-80, 19);
            GL11.glVertex2d(-77, 22);
            GL11.glVertex2d(-80, 25);
            GL11.glEnd();
            draw(slots, slots.get(1), transparency);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            int sideSize = (int) Math.round(slots.get(0).size * .75);
            Preview.ICONS.iconAt(2, (int) Math.round(slots.get(0).x), 0, sideSize);
            Preview.ICONS.iconAt(1, 0, 0, (int) Math.round(slots.get(1).size * .9));
            Preview.ICONS.iconAt(12, (int) Math.round(slots.get(2).x), 0, sideSize);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }
}
