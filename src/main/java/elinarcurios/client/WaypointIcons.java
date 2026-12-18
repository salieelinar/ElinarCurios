package elinarcurios.client;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import elinarcurios.waypoint.WaypointItemIcon;

final class WaypointIcons extends Gui {

    private final Minecraft mc = Minecraft.getMinecraft();
    private static final RenderItem itemRender = new RenderItem();
    private static final ResourceLocation SYMBOLS = new ResourceLocation(
        "elinarcurios",
        "textures/gui/waypoint_symbols.png");
    private final Map<WaypointItemIcon, ItemStack> iconStacks = new WeakHashMap<>();
    private final java.util.Set<ItemStack> failedRenders = java.util.Collections
        .newSetFromMap(new WeakHashMap<ItemStack, Boolean>());

    void iconAt(int index, int cx, int cy, int size) {
        if (index < 0 || size < 3) return;
        mc.getTextureManager()
            .bindTexture(SYMBOLS);
        GL11.glColor4f(1, 1, 1, 1);
        func_152125_a(cx - size / 2, cy - size / 2, (index % 16) * 32, (index / 16) * 32, 32, 32, size, size, 512, 512);
    }

    boolean drawStack(ItemStack stack, int cx, int cy, int size) {
        if (stack == null || failedRenders.contains(stack)) return false;
        int modelDepth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH);
        int attribDepth = GL11.glGetInteger(GL11.GL_ATTRIB_STACK_DEPTH);
        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glPushMatrix();
        float oldZ = itemRender.zLevel;
        float lightX = OpenGlHelper.lastBrightnessX, lightY = OpenGlHelper.lastBrightnessY;
        try {
            // The HUD draws flat tiles without depth writes. Give 3D icons the same lighting
            // and face occlusion as inventory slots, independent of the projected tile size.
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(true);
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
            GL11.glColor4f(1, 1, 1, 1);
            GL11.glTranslatef(cx - size / 2f, cy - size / 2f, 100);
            float scale = size / 16f;
            GL11.glScalef(scale, scale, scale);
            itemRender.renderItemAndEffectIntoGUI(mc.fontRenderer, mc.getTextureManager(), stack, 0, 0);
            return true;
        } catch (RuntimeException | LinkageError | AssertionError e) {
            failedRenders.add(stack);
            // Forge renderers can fail between startDrawing and draw, or while a nested matrix is pushed.
            try {
                Tessellator.instance.draw();
            } catch (IllegalStateException ignored) {
                // No pending vertices.
            }
            GL11.glMatrixMode(GL11.GL_MODELVIEW);
            for (int depth = GL11.glGetInteger(GL11.GL_MODELVIEW_STACK_DEPTH); depth > modelDepth + 1; depth--)
                GL11.glPopMatrix();
            for (int depth = GL11.glGetInteger(GL11.GL_ATTRIB_STACK_DEPTH); depth > attribDepth + 1; depth--)
                GL11.glPopAttrib();
            return false;
        } finally {
            itemRender.zLevel = oldZ;
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lightX, lightY);
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    void entryIcon(int fallback, WaypointItemIcon item, int cx, int cy, int size) {
        if (item != null && item.faceSprite() != null) {
            IIcon sprite = mc.getTextureMapBlocks()
                .getAtlasSprite(item.faceSprite());
            if (sprite != null && !"missingno".equals(sprite.getIconName())) {
                int color = item.color();
                mc.getTextureManager()
                    .bindTexture(TextureMap.locationBlocksTexture);
                GL11.glColor4ub((byte) (color >> 16), (byte) (color >> 8), (byte) color, (byte) 255);
                drawTexturedModelRectFromIcon(cx - size / 2, cy - size / 2, sprite, size, size);
                GL11.glColor4f(1, 1, 1, 1);
                return;
            }
        } else if (item != null) {
            if (!iconStacks.containsKey(item)) {
                ItemStack stack = null;
                try {
                    stack = item.stack();
                } catch (RuntimeException | LinkageError | AssertionError ignored) {
                    // A removed or incompatible mod item uses the built-in icon.
                }
                iconStacks.put(item, stack);
            }
            if (drawStack(iconStacks.get(item), cx, cy, size)) return;
            iconStacks.put(item, null);
        }
        iconAt(fallback, cx, cy, size);
    }

    static String fit(FontRenderer font, String value, int pixels) {
        if (font.getStringWidth(value) <= pixels) return value;
        int available = pixels - font.getStringWidth("…");
        if (available <= 0) return font.trimStringToWidth("…", pixels);
        int end = value.length();
        int suffix = value.offsetByCodePoints(end, -Math.min(2, value.codePointCount(0, end)));
        if (Character.isDigit(value.codePointAt(suffix))) {
            while (suffix > 0 && Character.isDigit(value.codePointBefore(suffix))) {
                suffix = value.offsetByCodePoints(suffix, -1);
            }
            String numbered = value.substring(suffix);
            int numberWidth = font.getStringWidth(numbered);
            if (numberWidth > available && numberWidth <= pixels) return numbered;
        }
        int tailSpace = Math.min(available, Math.max(available / 2, font.getStringWidth(value.substring(suffix))));
        int start = end;
        while (start > 0) {
            int previous = value.offsetByCodePoints(start, -1);
            if (font.getStringWidth(value.substring(previous)) > tailSpace) break;
            start = previous;
        }
        String tail = value.substring(start);
        String prefix = font.trimStringToWidth(value, Math.max(0, pixels - font.getStringWidth("…" + tail)));
        if (!prefix.isEmpty() && Character.isHighSurrogate(prefix.charAt(prefix.length() - 1)))
            prefix = prefix.substring(0, prefix.length() - 1);
        return prefix + "…" + tail;
    }
}
