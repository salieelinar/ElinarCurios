package elinarcurios.client.model;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** An indexed Blender mesh in vanilla biped pixels, with split normals and atlas UVs. */
final class WearableMesh {

    final FloatBuffer positions;
    final FloatBuffer normals;
    final FloatBuffer uv;
    final IntBuffer indices;

    WearableMesh(int vertexCount, int corners) {
        positions = BufferUtils.createFloatBuffer(Math.multiplyExact(vertexCount, 3));
        normals = BufferUtils.createFloatBuffer(positions.capacity());
        uv = BufferUtils.createFloatBuffer(Math.multiplyExact(vertexCount, 2));
        indices = BufferUtils.createIntBuffer(corners);
    }

    WearableMesh ready() {
        positions.flip();
        normals.flip();
        uv.flip();
        indices.flip();
        return this;
    }

    void draw(boolean translucent) {
        GL11.glPushAttrib(GL11.GL_LIGHTING_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glPushClientAttrib(GL11.GL_CLIENT_VERTEX_ARRAY_BIT);
        try {
            GL11.glShadeModel(GL11.GL_SMOOTH);
            if (translucent) {
                GL11.glDisable(GL11.GL_ALPHA_TEST);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                GL11.glDepthMask(false);
            }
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
        }
    }
}
