package elinarcurios.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;

/** The worn backpack, built around the dimensions of the vanilla player torso. */
@SideOnly(Side.CLIENT)
public final class ModelBackpack extends ModelBase {

    private static final ResourceLocation SHELL = new ResourceLocation(
        Reference.MOD_ID,
        "textures/models/spacetimeBackpack.png");
    private static final ResourceLocation WINDOW = new ResourceLocation(
        Reference.MOD_ID,
        "textures/models/spacetimeBackpackWindow.png");
    private static final int ATLAS_COLUMNS = 8;
    private static final int FRAME_SIZE = 24;
    private static final int ATLAS_SIZE = 256;
    private static final int FRAME_TIME = 2;

    private final ModelRenderer shell;

    public ModelBackpack() {
        textureWidth = 64;
        textureHeight = 64;

        shell = new ModelRenderer(this, 0, 0);
        shell.addBox(-3.5F, 2.0F, 2.5F, 7, 9, 3);
        addPart(0, 13, -4.0F, 3.0F, 2.85F, 8, 7, 2);
        addPart(22, 0, -3.0F, 3.0F, 5.35F, 6, 6, 1); // Window frame
        addPart(22, 9, -3.25F, 1.0F, 3.4F, 2, 2, 2);
        addPart(22, 9, 1.25F, 1.0F, 3.4F, 2, 2, 2);
        addPart(22, 23, -4.15F, 5.65F, 4.1F, 1, 2, 2);
        addPart(22, 23, 3.15F, 5.65F, 4.1F, 1, 2, 2);

        addHarness(-3.0F, -2.65F);
        addHarness(2.0F, 1.65F);
    }

    private void addHarness(final float shoulderX, final float buckleX) {
        addPart(32, 9, shoulderX, 0.5F, -2.75F, 1, 1, 6);
        addPart(32, 18, shoulderX, 1.5F, -2.75F, 1, 7, 1);
        addPart(22, 16, buckleX, 9.0F, 5.35F, 1, 2, 1);
        addPart(32, 28, buckleX, 9.4F, 5.6F, 1, 1, 1);
    }

    private void addPart(final int u, final int v, final float x, final float y, final float z, final int width,
        final int height, final int depth) {
        final ModelRenderer part = new ModelRenderer(this, u, v);
        part.addBox(x, y, z, width, height, depth);
        shell.addChild(part);
    }

    public void renderWorn(final ModelRenderer torso, final float scale, final long worldTicks) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(torso.rotationPointX * scale, torso.rotationPointY * scale, torso.rotationPointZ * scale);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleZ), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleY), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleX), 1.0F, 0.0F, 0.0F);

            Minecraft.getMinecraft().renderEngine.bindTexture(SHELL);
            shell.render(scale);
            drawPanel(scale, 1.26F, 9.56F, 10.48F, 5.51F, 0.0, 40.0 / 64.0, 14.0 / 64.0, 46.0 / 64.0);
            renderWindow(scale, worldTicks);
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void renderWindow(final float scale, final long worldTicks) {
        final int frame = (int) Math.floorMod(worldTicks / FRAME_TIME, (long) ATLAS_COLUMNS * ATLAS_COLUMNS);
        final int u = frame % ATLAS_COLUMNS * FRAME_SIZE;
        final int v = frame / ATLAS_COLUMNS * FRAME_SIZE;
        final float previousTorchLight = OpenGlHelper.lastBrightnessX;
        final float previousSkyLight = OpenGlHelper.lastBrightnessY;
        Minecraft.getMinecraft().renderEngine.bindTexture(WINDOW);
        try {
            OpenGlHelper.setLightmapTextureCoords(
                OpenGlHelper.lightmapTexUnit,
                Math.max(previousTorchLight, 176.0F),
                Math.max(previousSkyLight, 176.0F));
            drawPanel(
                scale,
                2.55F,
                3.45F,
                8.55F,
                6.36F,
                (u + 0.5) / ATLAS_SIZE,
                (v + 0.5) / ATLAS_SIZE,
                (u + FRAME_SIZE - 0.5) / ATLAS_SIZE,
                (v + FRAME_SIZE - 0.5) / ATLAS_SIZE);
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousTorchLight, previousSkyLight);
        }
    }

    private static void drawPanel(final float scale, final float halfWidth, final float top, final float bottom,
        final float depth, final double u0, final double v0, final double u1, final double v1) {
        final Tessellator tessellator = Tessellator.instance;
        final float x = halfWidth * scale;
        final float z = depth * scale;
        tessellator.startDrawingQuads();
        tessellator.setNormal(0.0F, 0.0F, 1.0F);
        tessellator.addVertexWithUV(-x, top * scale, z, u0, v0);
        tessellator.addVertexWithUV(x, top * scale, z, u1, v0);
        tessellator.addVertexWithUV(x, bottom * scale, z, u1, v1);
        tessellator.addVertexWithUV(-x, bottom * scale, z, u0, v1);
        tessellator.draw();
    }
}
