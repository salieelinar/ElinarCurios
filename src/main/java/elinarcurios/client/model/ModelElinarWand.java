package elinarcurios.client.model;

import java.awt.Color;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.ItemRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderBlocks;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import thaumcraft.client.lib.UtilsFX;
import thaumcraft.client.renderers.block.BlockRenderer;
import thaumcraft.common.Thaumcraft;
import thaumcraft.common.items.wands.ItemWandCasting;

/**
 * Four faces of starlit glass between two stepped copper collars. The focus remains
 * at the origin, with the shaft extending down the local Y axis.
 */
public class ModelElinarWand extends ModelBase {

    private static final ResourceLocation ATLAS = new ResourceLocation(
        "elinarcurios",
        "textures/models/wand_elinar_atlas.png");
    private static final ResourceLocation[] ROD_FRAMES = new ResourceLocation[128];
    private static final int ROD_FRAME_TIME = 3;
    private static final int CYCLE_TICKS = 96;
    private static final int GLYPHS_PER_FACE = 12;
    private static final int ROD_LENGTH = 36;
    private static final float GLYPH_SIZE = 1.96F;
    private static final float GLYPH_INSET = 1.85F;
    private static final float GLYPH_STEP = (ROD_LENGTH - GLYPH_SIZE - 2 * GLYPH_INSET) / (GLYPHS_PER_FACE - 1);
    private static final float UNIT = 1 / 16F;
    public static final float LENGTH = (ROD_LENGTH + 4) * UNIT;
    public static final float CENTER = LENGTH / 2 - UNIT;

    // Atlas layout in tools/make-wand-atlas.cjs. Each row is one glyph, from invisible to fully lit.
    private static final int GLYPH_STAGES = 30;
    private static final int TRIM_U = GLYPH_STAGES * 32;
    private static final int CAP_V = ROD_LENGTH * 16;
    private static final int END_V = CAP_V + 64;
    // Height from the outer end and half-width, both in sixteenths of a model unit.
    private static final int[] CAP_Y = { 0, 3, 7, 9, 29, 31, 36, 40, 43, 44, 47, 49 };
    private static final int[] CAP_RADIUS = { 18, 21, 21, 20, 20, 22, 22, 18, 18, 19, 19, 16 };

    static {
        for (int i = 0; i < ROD_FRAMES.length; i++) {
            ROD_FRAMES[i] = new ResourceLocation("elinarcurios", "textures/models/wand_rod_elinar_" + i + ".png");
        }
    }

    private final ModelRenderer Focus;
    private final RenderBlocks renderBlocks = new RenderBlocks();

    public ModelElinarWand() {
        this.textureWidth = 32;
        this.textureHeight = 32;
        this.Focus = new ModelRenderer(this, 0, 0);
        this.Focus.addBox(-3.0F, -6.0F, -3.0F, 6, 6, 6);
        this.Focus.setRotationPoint(0.0F, 0.0F, 0.0F);
        this.Focus.setTextureSize(64, 32);
        this.Focus.mirror = true;
    }

    public void render(final ItemStack wandStack, final float partialTicks) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (mc.renderEngine == null) return;
        final int ticks = mc.thePlayer == null ? 0 : mc.thePlayer.ticksExisted;
        renderBody(mc.renderEngine, ticks, partialTicks);

        final ItemWandCasting wand = (ItemWandCasting) wandStack.getItem();
        if (wand.getFocus(wandStack) != null) {
            this.renderFocus(wandStack, wand, wand.getFocusItem(wandStack), ticks);
        }
    }

    static void renderBody(final TextureManager textures, final int ticks, final float partialTicks) {
        final Tessellator t = Tessellator.instance;
        // The top eight rows of the original animation contain only stars. Tile those with
        // staggered offsets so the old permanently lit letters never show through the glass.
        textures.bindTexture(ROD_FRAMES[Math.floorMod(ticks / ROD_FRAME_TIME, ROD_FRAMES.length)]);
        t.startDrawingQuads();
        t.setBrightness(0xF000F0);
        for (int side = 0; side < 4; side++) {
            for (int i = 0; i < ROD_LENGTH / 2; i++) {
                final int x = (side * 5 + i * 7) % 16;
                // Convert 64x64 frame pixels to the same UV scale as the 1024x1024 atlas.
                face(t, side, 1 + 2 * i, 3 + 2 * i, 0.985F, 0.985F, x * 16, 0, 128, 128);
            }
        }
        t.draw();

        textures.bindTexture(ATLAS);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT);
        try {
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.005F);
            t.startDrawingQuads();
            t.setBrightness(0xD000D0);
            for (int side = 0; side < 4; side++) {
                face(t, side, 1, 1 + ROD_LENGTH, 1, 1, TRIM_U, 0, 32, CAP_V);
            }
            collar(t, false);
            collar(t, true);
            t.draw();

            // Adjacent faces alternate by half a cycle so a colour remains visible on one
            // face while its counterpart dissolves. Opposite faces share the same script.
            GL11.glDisable(GL11.GL_LIGHTING);
            t.startDrawingQuads();
            t.setBrightness(0xF000F0);
            final float time = Math.floorMod(ticks, CYCLE_TICKS) + partialTicks;
            for (int side = 0; side < 4; side++) {
                for (int i = 0; i < GLYPHS_PER_FACE; i++) {
                    final float phase = (time + side * (CYCLE_TICKS / 2) + i * (CYCLE_TICKS / GLYPHS_PER_FACE))
                        % CYCLE_TICKS;
                    final float lit = MathHelper.clamp_float((Math.min(phase, CYCLE_TICKS - phase) - 3) / 20, 0, 1);
                    final int stage = Math.round(lit * (GLYPH_STAGES - 1));
                    if (stage == 0) continue;
                    final float y = 1 + GLYPH_INSET + i * GLYPH_STEP;
                    final int row = (side % 2) * GLYPHS_PER_FACE + i;
                    face(t, side, y, y + GLYPH_SIZE, 1.01F, 1.01F, stage * 32, row * 32, 32, 32);
                }
            }
            t.draw();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static void collar(final Tessellator t, final boolean bottom) {
        final float end = bottom ? ROD_LENGTH + 3 : -1;
        final float step = bottom ? -UNIT : UNIT;
        for (int i = 1; i < CAP_Y.length; i++) {
            final int a = bottom ? i : i - 1;
            final int b = bottom ? i - 1 : i;
            final float y0 = end + CAP_Y[a] * step;
            final float y1 = end + CAP_Y[b] * step;
            final float r0 = CAP_RADIUS[a] * UNIT;
            final float r1 = CAP_RADIUS[b] * UNIT;
            for (int side = 0; side < 4; side++) {
                face(t, side, y0, y1, r0, r1, TRIM_U, CAP_V + CAP_Y[a], 48, CAP_Y[b] - CAP_Y[a]);
            }
        }
        final float r = CAP_RADIUS[0] * UNIT;
        final float z = bottom ? -r : r;
        t.setNormal(0, bottom ? 1 : -1, 0);
        vertex(t, -r, end, -z, TRIM_U, END_V);
        vertex(t, r, end, -z, TRIM_U + 40, END_V);
        vertex(t, r, end, z, TRIM_U + 40, END_V + 40);
        vertex(t, -r, end, z, TRIM_U, END_V + 40);
    }

    /** One side of a square section, optionally tapered. Always wind outwards. */
    private static void face(final Tessellator t, final int side, final float top, final float bottom, final float r0,
        final float r1, final int u, final int v, final int width, final int height) {
        final int nx = side == 1 ? 1 : side == 3 ? -1 : 0;
        final int nz = side == 0 ? -1 : side == 2 ? 1 : 0;
        final int x = nx - nz;
        final int z = nz + nx;
        t.setNormal(nx, 0, nz);
        vertex(t, x * r0, top, z * r0, u, v);
        vertex(t, z * r0, top, -x * r0, u + width, v);
        vertex(t, z * r1, bottom, -x * r1, u + width, v + height);
        vertex(t, x * r1, bottom, z * r1, u, v + height);
    }

    private static void vertex(final Tessellator t, final float x, final float y, final float z, final int u,
        final int v) {
        t.addVertexWithUV(x * UNIT, y * UNIT, z * UNIT, u / 1024F, v / 1024F);
    }

    private void renderFocus(final ItemStack wandStack, final ItemWandCasting wand, final ItemStack focusStack,
        final int ticks) {
        if (wand.getFocus(wandStack)
            .getOrnament(focusStack) != null) {
            GL11.glPushMatrix();
            GL11.glRotatef(180.0F, 1.0F, 0.0F, 0.0F);
            final Tessellator tessellator = Tessellator.instance;
            final IIcon icon = wand.getFocus(wandStack)
                .getOrnament(focusStack);
            final float f1 = icon.getMaxU();
            final float f2 = icon.getMinV();
            final float f3 = icon.getMinU();
            final float f4 = icon.getMaxV();
            RenderManager.instance.renderEngine.bindTexture(TextureMap.locationItemsTexture);
            GL11.glPushMatrix();
            GL11.glTranslatef(-0.25F, -0.1F, 0.0275F);
            GL11.glScaled(0.5, 0.5, 0.5);
            ItemRenderer.renderItemIn2D(tessellator, f1, f2, f3, f4, icon.getIconWidth(), icon.getIconHeight(), 0.1F);
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glTranslatef(-0.25F, -0.1F, 0.0275F);
            GL11.glScaled(0.5, 0.5, 0.5);
            ItemRenderer.renderItemIn2D(tessellator, f1, f2, f3, f4, icon.getIconWidth(), icon.getIconHeight(), 0.1F);
            GL11.glPopMatrix();
            GL11.glPopMatrix();
        }

        float alpha = 0.95F;
        if (wand.getFocus(wandStack)
            .getFocusDepthLayerIcon(focusStack) != null) {
            GL11.glPushMatrix();
            GL11.glTranslatef(0.0F, -0.09F, 0.0F);
            GL11.glScaled(0.16, 0.16, 0.16);
            Minecraft.getMinecraft().renderEngine.bindTexture(TextureMap.locationItemsTexture);
            this.renderBlocks.setRenderBoundsFromBlock(Blocks.stone);
            BlockRenderer.drawFaces(
                this.renderBlocks,
                null,
                wand.getFocus(wandStack)
                    .getFocusDepthLayerIcon(focusStack),
                false);
            GL11.glPopMatrix();
            alpha = 0.6F;
        }

        if (Thaumcraft.isHalloween) {
            UtilsFX.bindTexture("textures/models/spec_h.png");
        } else {
            UtilsFX.bindTexture("textures/models/wand.png");
        }

        GL11.glPushMatrix();
        GL11.glScaled(0.5, 0.5, 0.5);
        final Color c = new Color(
            wand.getFocus(wandStack)
                .getFocusColor(focusStack));
        GL11.glColor4f(c.getRed() / 255.0F, c.getGreen() / 255.0F, c.getBlue() / 255.0F, alpha);
        final int j = (int) (195.0F + MathHelper.sin(ticks / 3.0F) * 10.0F + 10.0F);
        final int k = j % 65536;
        final int l = j / 65536;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, k / 1.0F, l / 1.0F);
        this.Focus.render(0.0625F);
        GL11.glPopMatrix();
    }
}
