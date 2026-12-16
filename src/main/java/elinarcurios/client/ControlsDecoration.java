package elinarcurios.client;

import java.lang.reflect.Method;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.util.ResourceLocation;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.opengl.GL11;

/** Client-only decoration for the key list shipped with GTNH 2.9.x. Never replaces a key row or an input handler. */
public final class ControlsDecoration {

    private static final String LIST = "com.blamejared.controlling.client.gui.GuiNewKeyBindingList";
    private static final ResourceLocation LOGO = new ResourceLocation("elinarcurios", "textures/gui/keybindings.png");
    private static final int[] COLORS = { 0x64DFFF, 0x90B7FF, 0xC7A4FF, 0xFF9CCE, 0xFFC1E7, 0xB29EFF, 0x64DFFF };
    private static Access access;
    private static boolean unavailable;

    private ControlsDecoration() {}

    // Controlling is optional and absent from the server build classpath. Resolve only its public, unmapped API.
    private static final class Access {

        final Class<?> key;
        final Method binding;
        final Method category;
        final Method search;
        final Method type;

        Access(Class<?> list, Class<?> screen) throws ReflectiveOperationException {
            key = Class.forName(LIST + "$KeyEntry", false, list.getClassLoader());
            binding = key.getMethod("getKeybinding");
            category = key.getMethod("getCategoryEntry");
            search = screen.getMethod("getSearchString");
            type = screen.getMethod("getSearchType");
        }

        String query(GuiScreen screen) throws ReflectiveOperationException {
            String mode = ((Enum<?>) type.invoke(screen)).name();
            return "ALL".equals(mode) || "CATEGORY_NAME".equals(mode) ? (String) search.invoke(screen) : "";
        }
    }

    /** Return true only when we drew a replacement category label. */
    public static boolean draw(GuiListExtended list, int index, int count, int x, int y, int rowHeight, int top,
        int bottom, int scrollBar) {
        Class<?> listType = list.getClass();
        if (unavailable || !LIST.equals(listType.getName())) return false;
        Minecraft mc = Minecraft.getMinecraft();
        GuiScreen screen = mc.currentScreen;
        if (screen == null) return false;
        try {
            if (access == null) access = new Access(listType, screen.getClass());
            int step = list.getSlotHeight();
            Object entry = list.getListEntry(index);
            boolean header = !access.key.isInstance(entry);
            // A group is painted once, on its header or its first visible key if the header has scrolled off.
            if (!header && y - step + rowHeight >= top) return false;
            int first = header ? index + 1 : index;
            if (first >= count) return false;
            Object key = list.getListEntry(first);
            if (!access.key.isInstance(key)) return false;
            KeyBinding binding = (KeyBinding) access.binding.invoke(key);
            if (!KeyBindings.KEYS_CATEGORY.equals(binding.getKeyCategory())) return false;
            if (!TooltipSignature.NAME.equals(I18n.format(KeyBindings.KEYS_CATEGORY))) return false;
            Object category = access.category.invoke(key);
            int start = index;
            while (start > 0 && access.key.isInstance(list.getListEntry(start))) start--;
            if (list.getListEntry(start) != category) return false;

            // Sorting may insert the very same category object several times. Stop at the next header.
            int end = start + 1;
            int widest = 0;
            while (end < count) {
                Object row = list.getListEntry(end);
                if (!access.key.isInstance(row) || access.category.invoke(row) != category) break;
                KeyBinding action = (KeyBinding) access.binding.invoke(row);
                widest = Math.max(widest, mc.fontRenderer.getStringWidth(I18n.format(action.getKeyDescription())));
                end++;
            }
            int titleWidth = TooltipSignature.titleWidth();
            if (titleWidth == 0 || end <= index) return false;
            int left = Math.max(2, x - 149);
            int right = Math.min(Math.min(screen.width - 2, scrollBar - 3), x + 282);
            int center = screen.width / 2;
            if (Math.min(center - left, right - center) < titleWidth / 2 + 18) return false;
            int height = (end - start) * step;
            int logoSpace = Math.min(110, x + 95 - widest - left - 4);
            int logoSize = Math.min(Math.min(92, height - 10), logoSpace - 8);
            int groupY = y - (index - start) * step;
            paint(
                mc,
                left,
                right,
                groupY,
                height,
                top,
                bottom,
                center,
                titleWidth,
                logoSpace,
                logoSize,
                access.query(screen));
            return header;
        } catch (ReflectiveOperationException | ClassCastException | IllegalArgumentException | LinkageError e) {
            unavailable = true;
            LogManager.getLogger("ElinarCurios")
                .warn("Unsupported Controlling UI, keeping the original list", e);
            return false;
        }
    }

    private static void paint(Minecraft mc, int left, int right, int y, int height, int top, int bottom, int center,
        int titleWidth, int logoSpace, int logoSize, String query) {
        int scale = new ScaledResolution(mc, mc.displayWidth, mc.displayHeight).getScaleFactor();
        GL11.glPushAttrib(
            GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT
                | GL11.GL_CURRENT_BIT
                | GL11.GL_TEXTURE_BIT
                | GL11.GL_LIGHTING_BIT
                | GL11.GL_SCISSOR_BIT);
        try {
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(0, mc.displayHeight - bottom * scale, mc.displayWidth, (bottom - top) * scale);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            float phase = (Minecraft.getSystemTime() % 4800L) / 4800f;
            int blue = shade(phase + .04f);
            int pink = shade(phase + .59f);
            int base = y + height;
            GL11.glBegin(GL11.GL_QUADS);
            try {
                box(left + 1, y + 2, right, y + 20, 0xF128224B);
                box(left + 1, y + 20, right, base, 0xD3191935);
                gradient(left + 1, y + 2, left + 23, base, tint(blue, 50), tint(blue, 0));
                gradient(right - 22, y + 2, right, base, tint(pink, 0), tint(pink, 50));
                box(left, y + 3, left + 1, base, blue);
                box(right, y + 3, right + 1, base, pink);
                for (int i = 0; i < 2; i++) {
                    int line = i == 0 ? y + 1 : base + 1;
                    int corner = i == 0 ? y + 2 : base;
                    gradient(left + 2, line, right - 1, line + 1, blue, pink);
                    box(left + 1, corner, left + 2, corner + 1, blue);
                    box(right - 1, corner, right, corner + 1, pink);
                }
                int half = titleWidth / 2;
                paw(center - half - 16, y + 7, blue);
                paw(center + half + 7, y + 7, pink);
                int span = Math.min(center - left, right - center) - 14;
                if (span > half + 32) {
                    box(center - span + 6, y + 10, center - half - 25, y + 11, tint(blue, 117));
                    box(center + half + 25, y + 10, center + span - 5, y + 11, tint(pink, 117));
                    star(center - span, y + 10, blue);
                    star(center + span, y + 10, pink);
                }
            } finally {
                GL11.glEnd();
            }
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            if (logoSize >= 20) {
                drawLogo(mc, left + (logoSpace - logoSize) / 2, y + 1 + (height - logoSize) / 2, logoSize);
            }
            TooltipSignature.drawTitle(center - titleWidth / 2, y + 6, query);
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void drawLogo(Minecraft mc, int x, int y, int size) {
        mc.getTextureManager()
            .bindTexture(LOGO);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 1);
        GL11.glVertex2f(x, y + size);
        GL11.glTexCoord2f(1, 1);
        GL11.glVertex2f(x + size, y + size);
        GL11.glTexCoord2f(1, 0);
        GL11.glVertex2f(x + size, y);
        GL11.glTexCoord2f(0, 0);
        GL11.glVertex2f(x, y);
        GL11.glEnd();
    }

    private static void paw(int x, int y, int color) {
        box(x + 2, y, x + 4, y + 2, color);
        box(x + 5, y, x + 7, y + 2, color);
        box(x, y + 2, x + 2, y + 4, color);
        box(x + 7, y + 2, x + 9, y + 4, color);
        box(x + 3, y + 3, x + 6, y + 4, color);
        box(x + 2, y + 4, x + 7, y + 5, color);
        box(x + 1, y + 5, x + 8, y + 6, color);
        box(x + 1, y + 6, x + 4, y + 7, color);
        box(x + 5, y + 6, x + 8, y + 7, color);
    }

    private static void star(int x, int y, int color) {
        box(x - 2, y, x + 3, y + 1, color);
        box(x, y - 2, x + 1, y + 3, color);
    }

    private static int shade(float phase) {
        float u = (phase % 1) * 6;
        int i = (int) u;
        return tint(TooltipSignature.mix(COLORS[i], COLORS[i + 1], u - i), 255);
    }

    private static int tint(int rgb, int alpha) {
        return (alpha << 24) | (rgb & 0xFFFFFF);
    }

    private static void box(int x, int y, int right, int bottom, int color) {
        gradient(x, y, right, bottom, color, color);
    }

    private static void gradient(int x, int y, int right, int bottom, int start, int end) {
        color(start);
        GL11.glVertex2i(x, y);
        GL11.glVertex2i(x, bottom);
        color(end);
        GL11.glVertex2i(right, bottom);
        GL11.glVertex2i(right, y);
    }

    private static void color(int argb) {
        GL11.glColor4ub((byte) (argb >> 16), (byte) (argb >> 8), (byte) argb, (byte) (argb >> 24));
    }
}
