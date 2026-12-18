package elinarcurios.client;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.resources.I18n;

import org.lwjgl.opengl.GL11;

import elinarcurios.waypoint.WaypointBook;

/** Local editor state. Only the normal waypoint Save action sends the selected value. */
final class WaypointColorPicker extends Gui {

    private static final int COLUMNS = 8, PITCH = 17, WIDTH = COLUMNS * PITCH, OUTSIDE = -2;
    private final int x, y;
    int value;
    boolean open;

    WaypointColorPicker(int x, int y, int value) {
        this.x = x;
        this.y = y;
        this.value = value;
    }

    boolean overButton(int mx, int my) {
        return mx >= x && mx < x + 16 && my >= y && my < y + 16;
    }

    private int optionAt(int mx, int my) {
        int dx = mx - x, dy = my - (y + 22);
        if (dx < 0 || dx >= WIDTH || dy < 0 || dy >= 3 * PITCH) return OUTSIDE;
        if (dy < PITCH) return WaypointBook.FOLLOW_BAG;
        return (dy / PITCH - 1) * COLUMNS + dx / PITCH;
    }

    boolean click(int mx, int my, int button) {
        if (overButton(mx, my)) {
            if (button == 0) open = !open;
            if (button == 1) {
                value = WaypointBook.FOLLOW_BAG;
                open = false;
            }
            return true;
        }
        if (!open) return false;
        int choice = optionAt(mx, my);
        if (button == 0 && choice != OUTSIDE) value = choice;
        open = false;
        return true;
    }

    void draw(FontRenderer font, HoneycombStyle bag, int mx, int my) {
        HoneycombStyle style = bag.resolve(value);
        hex(x, y, 16, open || overButton(mx, my) ? 0xffffffff : 0xff8195ac);
        hex(x + 1, y + 1, 14, 0xff000000 | style.accent);
        if (value == WaypointBook.FOLLOW_BAG) {
            drawRect(x + 4, y + 3, x + 12, y + 13, 0xff182031);
            drawCenteredString(font, "D", x + 8, y + 4, 0xffffff);
        }
        if (!open) return;
        // Inventory icons can have written depth in front of the form.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
        try {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            drawPalette(font, bag, optionAt(mx, my));
        } finally {
            GL11.glPopAttrib();
        }
    }

    private void drawPalette(FontRenderer font, HoneycombStyle bag, int hover) {
        int top = y + 22;
        drawRect(x - 4, top - 4, x + WIDTH + 4, top + 3 * PITCH + 4, 0xff637c90);
        drawRect(x - 3, top - 3, x + WIDTH + 3, top + 3 * PITCH + 3, 0xff151a2b);
        for (int i = WaypointBook.FOLLOW_BAG; i < WaypointBook.COLOR_COUNT; i++) {
            boolean follow = i == WaypointBook.FOLLOW_BAG;
            int left = x + (follow ? 0 : i % COLUMNS * PITCH);
            int row = top + (follow ? 0 : (1 + i / COLUMNS) * PITCH);
            int right = left + (follow ? WIDTH : PITCH) - 1;
            int edge = i == value ? 0xffffffff : i == hover ? 0xff6ee7b7 : 0xff52637c;
            drawRect(left, row, right, row + 16, edge);
            drawRect(left + 1, row + 1, right - 1, row + 15, 0xff202a3c);
            drawRect(left + 2, row + 2, left + 14, row + 14, 0xff000000 | bag.resolve(i).accent);
        }
        String label = I18n.format("elinarcurios.wheel.followBag");
        drawString(font, label, x + 18, top + 4, 0xffe3edf7);
        String color = WaypointIcons.fit(font, bag.label(), WIDTH - 26 - font.getStringWidth(label));
        drawString(font, color, x + WIDTH - 4 - font.getStringWidth(color), top + 4, 0xffb9ccdf);
    }

    private static void hex(int left, int top, int size, int color) {
        int end = top + size;
        drawRect(left + 6, top, left + size - 6, end, color);
        drawRect(left + 4, top + 1, left + size - 4, end - 1, color);
        drawRect(left + 2, top + 2, left + size - 2, end - 2, color);
        drawRect(left, top + 3, left + size, end - 3, color);
    }
}
