package elinarcurios.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.model.AdvancedModelLoader;
import net.minecraftforge.client.model.IModelCustom;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;
import elinarcurios.common.Reference;

/** The worn backpack, built around the dimensions of the vanilla player torso. */
@SideOnly(Side.CLIENT)
public final class ModelBackpack {

    private static final ResourceLocation SHELL = new ResourceLocation(
        Reference.MOD_ID,
        "textures/models/spacetimeBackpack.png");
    private static final ResourceLocation WINDOW = new ResourceLocation(
        Reference.MOD_ID,
        "textures/models/spacetimeBackpackWindow.png");
    private static final int ATLAS_COLUMNS = 8;
    private static final int FRAME_SIZE = 96;
    private static final int ATLAS_SIZE = 1024;
    private static final int FRAME_TIME = 2;

    private static final ResourceLocation GEOMETRY = new ResourceLocation(
        Reference.MOD_ID,
        "models/spacetimeBackpack.obj");
    private IModelCustom mesh;
    private int shellList;
    private int bareHarnessList;
    private int armorHarnessList;
    private WearableMesh fittedShell;
    private WearableMesh fittedGlass;
    private boolean triedFittedModel;

    public void resetFittedModel() {
        triedFittedModel = false;
        fittedShell = null;
        fittedGlass = null;
    }

    private boolean hasFittedModel() {
        if (!triedFittedModel) {
            triedFittedModel = true;
            try {
                fittedShell = WearableMesh
                    .load(new ResourceLocation(Reference.MOD_ID, "models/fitted_backpack/shell.mesh.gz"));
                fittedGlass = WearableMesh
                    .load(new ResourceLocation(Reference.MOD_ID, "models/fitted_backpack/window.mesh.gz"));
            } catch (IllegalStateException missingResource) {
                fittedShell = null;
                fittedGlass = null;
            }
        }
        return fittedShell != null;
    }

    private int compilePart(final String group) {
        final int list = GLAllocation.generateDisplayLists(1);
        GL11.glNewList(list, GL11.GL_COMPILE);
        try {
            mesh.renderPart(group);
        } finally {
            GL11.glEndList();
        }
        return list;
    }

    private void renderShell(final float scale, final boolean armored) {
        if (mesh == null) {
            mesh = AdvancedModelLoader.loadModel(GEOMETRY);
            shellList = compilePart("Shell");
            bareHarnessList = compilePart("Harness");
            armorHarnessList = compilePart("ArmorHarness");
        }
        GL11.glPushMatrix();
        try {
            GL11.glScalef(scale, scale, scale);
            GL11.glCallList(shellList);
            GL11.glCallList(armored ? armorHarnessList : bareHarnessList);
        } finally {
            GL11.glPopMatrix();
        }
    }

    public void renderWorn(final ModelRenderer torso, final float scale, final long worldTicks, final boolean armored) {
        renderWorn(torso, scale, worldTicks, armored, false);
    }

    public void renderWorn(ModelRenderer torso, float scale, long worldTicks, boolean armored, boolean fitted) {
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(torso.rotationPointX * scale, torso.rotationPointY * scale, torso.rotationPointZ * scale);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleZ), 0.0F, 0.0F, 1.0F);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleY), 0.0F, 1.0F, 0.0F);
            GL11.glRotatef((float) Math.toDegrees(torso.rotateAngleX), 1.0F, 0.0F, 0.0F);

            Minecraft.getMinecraft().renderEngine.bindTexture(SHELL);
            if (fitted && hasFittedModel()) {
                GL11.glScalef(scale, scale, scale);
                fittedShell.draw(false);
                renderWindow(1, worldTicks, fittedGlass);
            } else {
                renderShell(scale, armored);
                renderWindow(scale, worldTicks, null);
            }
        } finally {
            GL11.glPopMatrix();
        }
    }

    private static void renderWindow(final float scale, final long worldTicks, final WearableMesh fittedWindow) {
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
            if (fittedWindow == null) {
                drawGlass(scale, u, v);
            } else {
                // UVs on the raised window already address frame zero of the original atlas.
                GL11.glMatrixMode(GL11.GL_TEXTURE);
                GL11.glPushMatrix();
                try {
                    GL11.glTranslatef((float) u / ATLAS_SIZE, (float) v / ATLAS_SIZE, 0);
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                    fittedWindow.draw(false);
                } finally {
                    GL11.glMatrixMode(GL11.GL_TEXTURE);
                    GL11.glPopMatrix();
                    GL11.glMatrixMode(GL11.GL_MODELVIEW);
                }
            }
        } finally {
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousTorchLight, previousSkyLight);
        }
    }

    // Cut corners of the glass in the same reference coordinates as the OBJ.
    private static final int[] GLASS_X = { 83, 69, 69, 83, 204, 218, 218, 204 };
    private static final int[] GLASS_Y = { 105, 119, 225, 239, 239, 225, 119, 105 };

    private static void drawGlass(final float scale, final int frameU, final int frameV) {
        final Tessellator tessellator = Tessellator.instance;
        tessellator.startDrawing(GL11.GL_TRIANGLE_FAN);
        tessellator.setNormal(0.0F, 0.0F, 1.0F);
        for (int i = 0; i < GLASS_X.length; i++) {
            final int x = GLASS_X[i];
            final int y = GLASS_Y[i];
            final double u = frameU + 0.5 + (x - 69) / 149.0 * (FRAME_SIZE - 1);
            final double v = frameV + 0.5 + (y - 105) / 134.0 * (FRAME_SIZE - 1);
            tessellator.addVertexWithUV(
                (144 - x) / 34.0 * scale,
                (0.85 + y / 34.0) * scale,
                5.99 * scale,
                u / ATLAS_SIZE,
                v / ATLAS_SIZE);
        }
        tessellator.draw();
    }
}
