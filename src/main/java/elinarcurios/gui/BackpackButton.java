package elinarcurios.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;
import elinarcurios.util.BagSettings;

/** Backpack-specific controls shared by the container screen and the floating window. */
@SideOnly(Side.CLIENT)
public final class BackpackButton extends GuiButton {

    public enum Style {
        TAB,
        FLAT_TAB,
        ACTION,
        STEP,
        SWITCH,
        CATEGORY,
        PENDING,
        CLASP
    }

    public static final int INK = 0xE7EDF0;
    public static final int MUTED = 0xBDCBD5;
    public static final int SLOT_HOVER = 0x459CBBD2;
    private static final int ACTIVE_TEXT = 0xFFF8FB;
    public static final ResourceLocation INVENTORY = skin("inventory");
    public static final ResourceLocation UNEQUIP = skin("unequip");
    public static final ResourceLocation SETTINGS = skin("settings");
    public static final ResourceLocation OVERLAY = skin("overlay");
    private static final ResourceLocation BUTTONS = skin("buttons");
    private static final ResourceLocation CATEGORIES = skin("categories");
    private final Style style;
    private int categoryPage;
    public boolean selected;

    public BackpackButton(int id, int x, int y, int width, int height, String label, Style style) {
        super(id, x, y, width, height, label);
        this.style = style;
    }

    public BackpackButton withCategoryIcon(int page) {
        categoryPage = page;
        return this;
    }

    private static ResourceLocation skin(String file) {
        return new ResourceLocation(Reference.MOD_ID, "textures/gui/backpack/" + file + ".png");
    }

    public static void background(Minecraft mc, ResourceLocation texture, int x, int y, int width, int height) {
        GL11.glColor4f(1, 1, 1, 1);
        mc.getTextureManager()
            .bindTexture(texture);
        Gui.func_146110_a(x, y, 0, 0, width, height, width, height);
    }

    @Override
    public void drawButton(Minecraft mc, int mx, int my) {
        if (!visible) return;
        boolean hover = enabled && mx >= xPosition
            && mx < xPosition + width
            && my >= yPosition
            && my < yPosition + height;
        draw(mc, xPosition, yPosition, width, height, displayString, style, selected, hover);
        if (style == Style.SWITCH && !enabled) {
            Gui.drawRect(xPosition, yPosition, xPosition + width, yPosition + height, 0x99344353);
        }
        if (style == Style.CATEGORY) {
            int left = xPosition + 6, top = yPosition + (height - 8) / 2;
            int ink = 0xFF000000 | (selected ? ACTIVE_TEXT : INK);
            if (categoryPage == BagSettings.PAGE_PROTECTION) {
                Gui.drawRect(left, top, left + 8, top + 5, ink);
                Gui.drawRect(left + 1, top + 5, left + 7, top + 6, ink);
                Gui.drawRect(left + 2, top + 6, left + 6, top + 7, ink);
                Gui.drawRect(left + 3, top + 7, left + 5, top + 8, ink);
                Gui.drawRect(left + 4, top + 1, left + 7, top + 4, 0xFF536779);
                Gui.drawRect(left + 4, top + 4, left + 6, top + 5, 0xFF536779);
                Gui.drawRect(left + 4, top + 5, left + 5, top + 6, 0xFF536779);
                GL11.glColor4f(1, 1, 1, 1);
                return;
            }
            if (categoryPage == BagSettings.PAGE_APPEARANCE) {
                Gui.drawRect(left, top, left + 2, top + 4, ink);
                Gui.drawRect(left + 6, top, left + 8, top + 4, ink);
                Gui.drawRect(left, top + 2, left + 8, top + 6, ink);
                Gui.drawRect(left + 1, top + 6, left + 7, top + 7, ink);
                Gui.drawRect(left + 2, top + 3, left + 3, top + 5, 0xFF384C5F);
                Gui.drawRect(left + 5, top + 3, left + 6, top + 5, 0xFF384C5F);
                GL11.glColor4f(1, 1, 1, 1);
                return;
            }
            mc.getTextureManager()
                .bindTexture(CATEGORIES);
            int color = selected ? ACTIVE_TEXT : INK;
            GL11.glColor3ub((byte) (color >> 16), (byte) (color >> 8), (byte) color);
            int index = categoryPage > BagSettings.PAGE_PROTECTION ? categoryPage - 2 : categoryPage - 1;
            Gui.func_146110_a(left, top, index * 8, 0, 8, 8, 32, 8);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }

    public static void draw(Minecraft mc, int x, int y, int w, int h, String label, Style style, boolean active,
        boolean hover) {
        if (style != Style.FLAT_TAB || active || hover) {
            int row = active ? (hover ? 4 : 2) : (hover ? 3 : 0);
            if (!active && !hover) {
                if (style == Style.ACTION) row = 5;
                if (style == Style.PENDING) row = 6;
                if (style == Style.STEP || style == Style.SWITCH) row = 1;
            }
            GL11.glColor4f(1, 1, 1, 1);
            mc.getTextureManager()
                .bindTexture(BUTTONS);
            Tessellator t = Tessellator.instance;
            t.startDrawingQuads();
            slice(t, x, y, 3, h, 0, 3, row);
            slice(t, x + 3, y, w - 6, h, 3, 29, row);
            slice(t, x + w - 3, y, 3, h, 29, 32, row);
            t.draw();
        }
        int middle = x + w / 2;
        if (style == Style.CLASP) {
            int left = x + 5;
            int top = y + (h - 6) / 2;
            Gui.drawRect(left, top, left + 8, top + 6, 0xFFB6CDDB);
            Gui.drawRect(left + 1, top + 1, left + 7, top + 5, 0xFF425A70);
            Gui.drawRect(left + 3, top + 2, left + 4, top + 6, 0xFFB6CDDB);
            middle += 6;
        }
        if (style == Style.SWITCH) {
            int k = active ? x + w - 12 : x + 3;
            Gui.drawRect(k, y + 3, k + 9, y + h - 3, 0xFF5F7486);
            Gui.drawRect(k + 1, y + 3, k + 8, y + h - 4, 0xFFE0E4E6);
            middle += active ? -5 : 5;
        }
        if (active && style == Style.CATEGORY) Gui.drawRect(x + 2, y + 3, x + 4, y + h - 3, 0xFFE1AAC6);
        mc.fontRenderer.drawString(
            label,
            style == Style.CATEGORY || style == Style.PENDING ? x + 17
                : middle - mc.fontRenderer.getStringWidth(label) / 2,
            y + (h - mc.fontRenderer.FONT_HEIGHT) / 2,
            style == Style.PENDING ? 0xC4C5C6 : active ? ACTIVE_TEXT : INK);
    }

    private static void slice(Tessellator t, int x, int y, int w, int h, int u0, int u1, int row) {
        double top = row / 7.0;
        double bottom = (row + 1) / 7.0;
        t.addVertexWithUV(x, y + h, 0, u0 / 32.0, bottom);
        t.addVertexWithUV(x + w, y + h, 0, u1 / 32.0, bottom);
        t.addVertexWithUV(x + w, y, 0, u1 / 32.0, top);
        t.addVertexWithUV(x, y, 0, u0 / 32.0, top);
    }
}
