package elinarcurios.client.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.zip.GZIPInputStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.IResource;
import net.minecraft.util.ResourceLocation;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

/** An indexed Blender mesh in vanilla biped pixels, with split normals and atlas UVs. */
final class WearableMesh {

    private static final int MAGIC = 0x574d4632; // WMF2
    final FloatBuffer positions;
    final FloatBuffer normals;
    final FloatBuffer uv;
    final IntBuffer indices;

    private WearableMesh(int vertexCount, int corners) {
        positions = BufferUtils.createFloatBuffer(Math.multiplyExact(vertexCount, 3));
        normals = BufferUtils.createFloatBuffer(positions.capacity());
        uv = BufferUtils.createFloatBuffer(Math.multiplyExact(vertexCount, 2));
        indices = BufferUtils.createIntBuffer(corners);
    }

    static WearableMesh load(ResourceLocation file) {
        try {
            IResource resource = Minecraft.getMinecraft()
                .getResourceManager()
                .getResource(file);
            try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(new GZIPInputStream(resource.getInputStream()), 65536))) {
                int tag = in.readInt();
                if (tag != MAGIC) return readLegacy(in, tag);
                int vertexCount = in.readInt();
                int corners = Math.multiplyExact(in.readInt(), 3);
                WearableMesh mesh = new WearableMesh(vertexCount, corners);
                for (int i = 0; i < vertexCount; i++) {
                    mesh.positions.put(in.readFloat())
                        .put(in.readFloat())
                        .put(in.readFloat());
                    mesh.normals.put(in.readFloat())
                        .put(in.readFloat())
                        .put(in.readFloat());
                    mesh.uv.put(in.readFloat())
                        .put(in.readFloat());
                }
                for (int i = 0; i < corners; i++) {
                    int index = in.readInt();
                    if (index < 0 || index >= vertexCount) throw new IOException("Vertex index out of range: " + index);
                    mesh.indices.put(index);
                }
                return mesh.ready();
            }
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + file, e);
        }
    }

    // Resource packs made for the previous suit store quantised, unindexed corners.
    private static WearableMesh readLegacy(DataInputStream in, int triangles) throws IOException {
        if (triangles < 0) throw new IOException("Invalid triangle count");
        int corners = Math.multiplyExact(triangles, 3);
        WearableMesh mesh = new WearableMesh(corners, corners);
        for (int i = 0; i < corners; i++) {
            mesh.positions.put(in.readShort() / 1024f)
                .put(in.readShort() / 1024f)
                .put(in.readShort() / 1024f);
            mesh.normals.put(in.readByte() / 127f)
                .put(in.readByte() / 127f)
                .put(in.readByte() / 127f);
            mesh.uv.put(in.readUnsignedByte() / 256f)
                .put(in.readUnsignedByte() / 256f);
            mesh.indices.put(i);
        }
        return mesh.ready();
    }

    private WearableMesh ready() {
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
