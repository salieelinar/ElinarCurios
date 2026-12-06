package elinarcurios.client.model;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import elinarcurios.common.Reference;

/** Continuous hip weights across the two moving thighs, zipper and fixed waist. */
final class LatexSuitHip {

    private static final ResourceLocation FILE = new ResourceLocation(
        Reference.MOD_ID,
        "models/latex_cat_suit/Pelvis.mesh.gz");
    private final IntBuffer indices;
    private final FloatBuffer uv;
    private final FloatBuffer positions;
    private final FloatBuffer normals;
    private final float[] rest;
    private final float[] positionData;
    private final float[] normalData;
    private final float[] pose = new float[36];
    private final float[] lastPose = new float[36];

    LatexSuitHip() {
        WearableMesh mesh = WearableMesh.load(FILE);
        indices = mesh.indices;
        int count = mesh.positions.limit() / 3;
        uv = mesh.uv;
        rest = new float[count * 8];
        float waist = (float) ((1.409 - .976) * 12 / .589);
        float thigh = (float) (24 - .74 * 12 / .82);
        for (int i = 0; i < rest.length; i += 8) {
            mesh.positions.get(rest, i, 3);
            mesh.normals.get(rest, i + 3, 3);
            float x = rest[i], y = rest[i + 1];
            float moving = ease((y - waist) / (thigh - waist));
            // Keep the central zipper on the gusset while the thighs swing apart.
            float gusset = 1 - ease((y - 12.24f) / (thigh - 12.24f));
            moving *= 1 - gusset * (1 - ease((Math.abs(x) - .72f) / 2.6f));
            float halfWidth = 2.4f * gusset;
            float left = halfWidth < .0001f ? (x > 0 ? 1 : 0) : ease(.5f + x / (2 * halfWidth));
            rest[i + 6] = moving * left;
            rest[i + 7] = moving * (1 - left);
        }
        positionData = new float[count * 3];
        normalData = new float[positionData.length];
        positions = BufferUtils.createFloatBuffer(positionData.length);
        normals = BufferUtils.createFloatBuffer(positionData.length);
        Arrays.fill(lastPose, Float.NaN);
    }

    private static float ease(float t) {
        t = Math.min(1, Math.max(0, t));
        return t * t * (3 - 2 * t);
    }

    // Same translation and Rz * Ry * Rx order as ModelRenderer.render().
    private void joint(int i, ModelRenderer p, float bindX, float bindY, float scale) {
        float cx = (float) Math.cos(p.rotateAngleX), sx = (float) Math.sin(p.rotateAngleX);
        float cy = (float) Math.cos(p.rotateAngleY), sy = (float) Math.sin(p.rotateAngleY);
        float cz = (float) Math.cos(p.rotateAngleZ), sz = (float) Math.sin(p.rotateAngleZ);
        pose[i] = cz * cy;
        pose[i + 1] = cz * sy * sx - sz * cx;
        pose[i + 2] = cz * sy * cx + sz * sx;
        pose[i + 4] = sz * cy;
        pose[i + 5] = sz * sy * sx + cz * cx;
        pose[i + 6] = sz * sy * cx - cz * sx;
        pose[i + 8] = -sy;
        pose[i + 9] = cy * sx;
        pose[i + 10] = cy * cx;
        pose[i + 3] = p.rotationPointX + p.offsetX / scale - pose[i] * bindX - pose[i + 1] * bindY;
        pose[i + 7] = p.rotationPointY + p.offsetY / scale - pose[i + 4] * bindX - pose[i + 5] * bindY;
        pose[i + 11] = p.rotationPointZ + p.offsetZ / scale - pose[i + 8] * bindX - pose[i + 9] * bindY;
    }

    private void update(ModelBiped biped, float scale) {
        joint(0, biped.bipedBody, 0, 0, scale);
        joint(12, biped.bipedLeftLeg, 1.9f, 12, scale);
        joint(24, biped.bipedRightLeg, -1.9f, 12, scale);
        if (Arrays.equals(pose, lastPose)) return;
        for (int i = 0, j = 0; i < rest.length; i += 8) {
            float left = rest[i + 6], right = rest[i + 7], body = 1 - left - right;
            for (int k = 0; k < 12; k += 4, j++) {
                float a = body * pose[k] + left * pose[k + 12] + right * pose[k + 24];
                float b = body * pose[k + 1] + left * pose[k + 13] + right * pose[k + 25];
                float c = body * pose[k + 2] + left * pose[k + 14] + right * pose[k + 26];
                positionData[j] = a * rest[i] + b * rest[i + 1]
                    + c * rest[i + 2]
                    + body * pose[k + 3]
                    + left * pose[k + 15]
                    + right * pose[k + 27];
                normalData[j] = a * rest[i + 3] + b * rest[i + 4] + c * rest[i + 5];
            }
        }
        positions.clear();
        positions.put(positionData)
            .flip();
        normals.clear();
        normals.put(normalData)
            .flip();
        System.arraycopy(pose, 0, lastPose, 0, pose.length);
    }

    void render(ModelBiped biped, float scale) {
        update(biped, scale);
        GL11.glPushMatrix();
        GL11.glPushAttrib(GL11.GL_LIGHTING_BIT | GL11.GL_ENABLE_BIT);
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        try {
            if (biped.isChild) {
                GL11.glScalef(.5f, .5f, .5f);
                GL11.glTranslatef(0, 24 * scale, 0);
            }
            GL11.glScalef(scale, scale, scale);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glEnable(GL11.GL_NORMALIZE);
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            GL11.glVertexPointer(3, 0, positions);
            GL11.glNormalPointer(0, normals);
            GL11.glTexCoordPointer(2, 0, uv);
            GL11.glDrawElements(GL11.GL_TRIANGLES, indices);
        } finally {
            GL11.glPopClientAttrib();
            GL11.glPopAttrib();
            GL11.glPopMatrix();
        }
    }
}
