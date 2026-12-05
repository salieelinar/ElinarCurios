package elinarcurios.client.model;

import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.Tessellator;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
public final class ModelUniversalManaPool extends ModelBase {

    private static final float MODEL_SCALE = 1.0F / 16.0F;
    private static final float RIM_Y = 8.0F;
    private static final float ARCH_START = 16.0F / 6.0F;
    private static final float ARCH_END = 16.0F - ARCH_START;
    private static final float ARCH_HEIGHT = 1.65F;
    private static final float EAR_START = 3.9F;
    private static final float EAR_TIP = 4.75F;
    private static final float EAR_END = 6.15F;
    private static final float EAR_HEIGHT = 1.75F;

    // Profile of the north wall in block pixels. Include the ear corners so the ears rise from the curved rim.
    private static final float[] PROFILE = { 0, ARCH_START, 3.25F, EAR_START, EAR_TIP, EAR_END, 6.75F, 7.4F, 8.0F, 8.6F,
        9.25F, 16.0F - EAR_END, 16.0F - EAR_TIP, 16.0F - EAR_START, 12.75F, ARCH_END, 16.0F };

    private final ModelRenderer[] boxes;

    public ModelUniversalManaPool() {
        textureWidth = 64;
        textureHeight = 32;
        boxes = new ModelRenderer[] { box(-8, 23, -8, 16, 1, 16), box(-8, 16, -8, 16, 7, 1), box(-8, 16, -7, 1, 7, 14),
            box(7, 16, -7, 1, 7, 14) };
    }

    public void render() {
        GL11.glPushMatrix();
        try {
            GL11.glTranslatef(0.5F, 1.5F, 0.5F);
            GL11.glScalef(1, -1, -1);
            for (final ModelRenderer box : boxes) {
                box.render(MODEL_SCALE);
            }
        } finally {
            GL11.glPopMatrix();
        }
        renderCatWall();
    }

    private ModelRenderer box(final int x, final int y, final int z, final int width, final int height,
        final int depth) {
        final ModelRenderer part = new ModelRenderer(this, 0, 0);
        part.addBox(0, 0, 0, width, height, depth);
        part.setRotationPoint(x, y, z);
        return part;
    }

    private static float rimHeight(final float x) {
        final float t = Math.max(0, Math.min(1, (x - ARCH_START) / (ARCH_END - ARCH_START)));
        final float arch = 4 * t * (1 - t);
        final float half = Math.min(x, 16 - x);
        final float ear = Math
            .max(0, Math.min((half - EAR_START) / (EAR_TIP - EAR_START), (EAR_END - half) / (EAR_END - EAR_TIP)));
        return RIM_Y + ARCH_HEIGHT * arch * arch + EAR_HEIGHT * ear;
    }

    private static void renderCatWall() {
        final Tessellator mesh = Tessellator.instance;
        mesh.startDrawingQuads();
        for (int i = 1; i < PROFILE.length; i++) {
            final float left = PROFILE[i - 1];
            final float right = PROFILE[i];
            final float leftY = rimHeight(left);
            final float rightY = rimHeight(right);

            mesh.setNormal(0, 0, -1);
            vertex(mesh, left, 1, 0, 18 + left, 8);
            vertex(mesh, left, leftY, 0, 18 + left, 1);
            vertex(mesh, right, rightY, 0, 18 + right, 1);
            vertex(mesh, right, 1, 0, 18 + right, 8);

            mesh.setNormal(0, 0, 1);
            vertex(mesh, left, 1, 1, 17 - left, 8);
            vertex(mesh, right, 1, 1, 17 - right, 8);
            vertex(mesh, right, rightY, 1, 17 - right, 1);
            vertex(mesh, left, leftY, 1, 17 - left, 1);

            final float dx = right - left;
            final float dy = rightY - leftY;
            final float length = (float) Math.sqrt(dx * dx + dy * dy);
            mesh.setNormal(-dy / length, dx / length, 0);
            vertex(mesh, left, leftY, 0, 1 + left, 0);
            vertex(mesh, left, leftY, 1, 1 + left, 1);
            vertex(mesh, right, rightY, 1, 1 + right, 1);
            vertex(mesh, right, rightY, 0, 1 + right, 0);
        }
        mesh.setNormal(-1, 0, 0);
        vertex(mesh, 0, 1, 0, 0, 8);
        vertex(mesh, 0, 1, 1, 1, 8);
        vertex(mesh, 0, RIM_Y, 1, 1, 1);
        vertex(mesh, 0, RIM_Y, 0, 0, 1);
        mesh.setNormal(1, 0, 0);
        vertex(mesh, 16, 1, 1, 17, 8);
        vertex(mesh, 16, 1, 0, 18, 8);
        vertex(mesh, 16, RIM_Y, 0, 18, 1);
        vertex(mesh, 16, RIM_Y, 1, 17, 1);
        mesh.draw();
    }

    private static void vertex(final Tessellator mesh, final float x, final float y, final float z, final float u,
        final float v) {
        mesh.addVertexWithUV(x * MODEL_SCALE, y * MODEL_SCALE, z * MODEL_SCALE, u / 64.0F, v / 32.0F);
    }
}
