package elinarcurios.gui;

import static elinarcurios.gui.BeamVoidDisplay.COLUMN;
import static elinarcurios.gui.BeamVoidDisplay.HEIGHT;
import static elinarcurios.gui.BeamVoidDisplay.LEFT;
import static elinarcurios.gui.BeamVoidDisplay.ORDER;
import static elinarcurios.gui.BeamVoidDisplay.ROW;
import static elinarcurios.gui.BeamVoidDisplay.TOP;
import static elinarcurios.gui.BeamVoidDisplay.WIDTH;

import java.math.BigDecimal;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.value.sync.LongSyncValue;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;
import gtnhlanth.common.beamline.Particle;

/** The frame, labels and proportional counters share an atlas. GT supplies the actual particle icons. */
@SideOnly(Side.CLIENT)
final class BeamVoidStorageRenderer {

    private static final ResourceLocation ATLAS = new ResourceLocation(Reference.MOD_ID, "textures/gui/beam_void.png");
    private static final ResourceLocation STICK = new ResourceLocation(
        "gregtech",
        "textures/items/gt.metaitem.01/708.png");
    private static final String GLYPHS = "0123456789,.%/+-<";
    private static final int AQUA = 0x8CEBF1;
    private static final int MINT = 0x8CE9D4;
    private static final int AMBER = 0xFFDA90;
    private static final int WHITE = 0xFFFFFF;

    private final BeamVoidDisplay data;
    private final ResourceLocation[] icons;
    private final String[] charge;
    private final String[] mass;

    BeamVoidStorageRenderer(int count) {
        data = new BeamVoidDisplay(count);
        icons = new ResourceLocation[count];
        charge = new String[count];
        mass = new String[count];
        for (int i = 0; i < count; i++) {
            Particle particle = Particle.getParticleFromId(i);
            icons[i] = particle.getTexture()
                .getLocation();
            charge[i] = (particle.getCharge() > 0 ? "+" : "") + decimal(particle.getCharge());
            mass[i] = decimal(particle.getMass());
        }
    }

    private static String decimal(float value) {
        return new BigDecimal(Float.toString(value)).stripTrailingZeros()
            .toPlainString();
    }

    void draw(int width, int height, int mouseX, int mouseY, LongSyncValue[] counts, int inputs, int outputs) {
        if (width <= 0 || height <= 0) return;
        for (int i = 0; i < counts.length; i++) data.setAmount(i, counts[i].getLongValue());
        data.update(inputs, outputs);
        int hover = BeamVoidDisplay.particleAt(mouseX * WIDTH / width, mouseY * HEIGHT / height, counts.length);
        Minecraft mc = Minecraft.getMinecraft();
        boolean zh = mc.gameSettings.language.startsWith("zh");
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glScalef(width / (float) WIDTH, height / (float) HEIGHT, 1);
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            mc.getTextureManager()
                .bindTexture(ATLAS);
            drawBoard(zh, hover);
            drawIcons(hover);
        } finally {
            GL11.glPopMatrix();
            GL11.glPopAttrib();
        }
    }

    private void drawBoard(boolean zh, int hover) {
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        sprite(0, 0, WIDTH, HEIGHT, 0, 0);
        if (!zh) {
            sprite(8, 8, 472, 45, 8, 330);
            sprite(9, 276, 470, 43, 9, 376);
        }
        // Three digits at the original size. Larger values fit the same field without truncation.
        number(data.inputText, 367.5f, 30.3f, 15.3f, 29, .5f, 0x70EDDA);
        number(data.outputText, 459, 30.3f, 15.3f, 29, .5f, 0xC9ADFF);
        for (int i = 0; i < ORDER.length; i++) {
            int id = ORDER[i];
            int x = LEFT + i % 3 * COLUMN;
            int y = TOP + i / 3 * ROW;
            if (id >= data.values.length) {
                // 2.9.0 has no glueball or neutral pion. Keep the other slots stationary.
                sprite(x, y, 154, 30, 256, 554);
                continue;
            }
            long amount = data.values[id];
            if (amount == 0) rect(x, y, 154, 30, 0x091424, 79);
            if (id == hover) {
                rect(x, y, 154, 30, 0x48D6F0, 31);
                rect(x, y, 154, .7f, AQUA, 255);
                rect(x, y + 29.3f, 154, .7f, AQUA, 255);
                rect(x, y, .7f, 30, AQUA, 255);
                rect(x + 153.3f, y, .7f, 30, AQUA, 255);
            }
            if (amount == Long.MAX_VALUE) rect(x + 11.3f, y + 25.6f, 10.9f, 1.1f, AMBER, 255);
            number(data.amounts[id], x + 33, y + 21.3f, 10.55f, 115, 0, amount == 0 ? 0x839AAE : AQUA);
        }
        drawSummary(zh, hover);
        t.draw();
    }

    private void drawSummary(boolean zh, int hover) {
        int accent = data.basisPoints == 10000 ? AMBER : MINT;
        number(data.sum, 65, 287, 9.8f, 137, 0, 0xA1F6FA);
        number(data.stored, 251.7f, 287, 9.75f, 13, 1, MINT);
        number(data.typeLimit, 251.7f, 287, 9.75f, 17, 0, 0xD8E3F0);
        number(data.percent, 470, 287, 9.5f, 30, 1, accent);
        for (int i = 0; i < 40; i++) {
            float x = 324.6f + i * 2.81f;
            float fill = Math.min(1, data.basisPoints / 250f - i);
            rect(x, 283.15f, 2, 7.6f, 0x4C647D, 255);
            if (fill > 0) rect(x, 283.15f, 2 * fill, 7.6f, accent, 255);
        }
        if (hover < 0) {
            float w = number(data.space, 469.5f, 309, 9.1f, 151, 1, accent);
            sprite(418 - w, 302, 44, 14, zh ? 0 : 48, 583);
            return;
        }
        sprite(9, 299, 470, 20, 9, zh ? 422 : 444);
        sprite(32, 302, 56, 14, hover % 7 * 70, (zh ? 468 : 510) + hover / 7 * 14);
        number(data.room[hover], 130.5f, 309, 9.1f, 111, 0, data.values[hover] == Long.MAX_VALUE ? AMBER : AQUA);
        number(charge[hover], 287, 309, 9.2f, 32, 0, 0xC1BEFF);
        number(mass[hover], 414, 309, 8.8f, 38, 1, 0xDEEAFF);
    }

    private void drawIcons(int hover) {
        for (int i = 0; i < ORDER.length; i++) {
            int id = ORDER[i];
            if (id >= data.values.length) continue;
            icon(
                icons[id],
                LEFT + i % 3 * COLUMN + 7.75f,
                TOP + i / 3 * ROW + 5.9f,
                18,
                data.values[id] == 0 ? 140 : 255);
        }
        if (hover >= 0) icon(icons[hover], 15, 301.7f, 14.6f, 255);
        else icon(STICK, 15.5f, 301.5f, 15, 255);
    }

    private static void icon(ResourceLocation texture, float x, float y, float size, int alpha) {
        Minecraft.getMinecraft()
            .getTextureManager()
            .bindTexture(texture);
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.setColorRGBA_I(WHITE, alpha);
        t.addVertexWithUV(x, y + size, 0, 0, 1);
        t.addVertexWithUV(x + size, y + size, 0, 1, 1);
        t.addVertexWithUV(x + size, y, 0, 1, 0);
        t.addVertexWithUV(x, y, 0, 0, 0);
        t.draw();
    }

    /** Fixed digit advances, narrower separators. Scale only when the whole field won't fit. */
    private static float number(String text, float x, float y, float size, float limit, float anchor, int color) {
        float units = 0;
        for (int i = 0; i < text.length(); i++) units += advance(text.charAt(i));
        float step = Math.min(size / 16, limit / units);
        float w = units * step;
        x -= w * anchor;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            float width = advance(ch) * step;
            int glyph = GLYPHS.indexOf(ch);
            if (glyph >= 0) {
                quad(
                    x + width / 2 - 6 * step,
                    y - size * .625f,
                    12 * step,
                    size * 1.25f,
                    glyph * 12,
                    554,
                    12,
                    20,
                    color,
                    255);
            }
            x += width;
        }
        return w;
    }

    private static float advance(char ch) {
        return ch == ',' || ch == '.' ? 5 : 9;
    }

    private static void sprite(float x, float y, float w, float h, float u, float v) {
        quad(x, y, w, h, u, v, w, h, WHITE, 255);
    }

    private static void rect(float x, float y, float w, float h, int color, int alpha) {
        quad(x, y, w, h, 220, 562, 1, 1, color, alpha);
    }

    // Coordinates in the 512 x 608 design grid, baked at 3x in tools/make-beam-storage-gui.cjs.
    private static void quad(float x, float y, float w, float h, float u, float v, float tw, float th, int color,
        int alpha) {
        Tessellator t = Tessellator.instance;
        t.setColorRGBA_I(color, alpha);
        t.addVertexWithUV(x, y + h, 0, u / 512, (v + th) / 608);
        t.addVertexWithUV(x + w, y + h, 0, (u + tw) / 512, (v + th) / 608);
        t.addVertexWithUV(x + w, y, 0, (u + tw) / 512, v / 608);
        t.addVertexWithUV(x, y, 0, u / 512, v / 608);
    }
}
