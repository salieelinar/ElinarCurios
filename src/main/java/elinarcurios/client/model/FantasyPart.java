package elinarcurios.client.model;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.FloatBuffer;

import org.lwjgl.opengl.GL11;

/** A CAT1 part. Rigid meshes stay in bind space. Only joint blends and shape keys need CPU updates. */
final class FantasyPart {

    final String name;
    final WearableMesh mesh;
    final int bone;
    private final byte[] joints;
    private final float[] weight;
    private final String[] names;
    private final float[] amounts;
    private final float[][] deltas;
    private final float[] rest;
    private final float[] vector = new float[6];
    private float soleX = Float.NaN, soleY, soleZ, lowest;

    FantasyPart(DataInputStream in) throws IOException {
        name = in.readUTF();
        bone = in.readByte();
        int shapes = in.readUnsignedByte();
        int size = in.readInt(), indices = in.readInt();
        if (size <= 0 || size > 100000
            || indices <= 0
            || indices > 500000
            || indices % 3 != 0
            || bone < -1
            || bone >= 6
            || shapes > 3) throw new IOException("Invalid cat mesh " + name);
        mesh = new WearableMesh(size, indices);
        rest = bone < 0 || shapes > 0 ? new float[size * 6] : null;
        for (int i = 0; i < size; i++) {
            for (int k = 0; k < 6; k++) {
                float v = in.readFloat();
                if (rest != null) rest[i * 6 + k] = v;
                (k < 3 ? mesh.positions : mesh.normals).put(v);
            }
            mesh.uv.put(in.readFloat())
                .put(in.readFloat());
        }
        for (int i = 0; i < indices; i++) {
            int index = in.readInt();
            if (index < 0 || index >= size) throw new IOException("Invalid triangle in " + name);
            mesh.indices.put(index);
        }
        mesh.ready();
        if (bone < 0) {
            joints = new byte[size * 2];
            in.readFully(joints);
            for (byte j : joints) if (j < 0 || j >= 6) throw new IOException("Invalid joint " + name);
            weight = new float[size];
            for (int i = 0; i < size; i++) weight[i] = in.readFloat();
        } else {
            joints = null;
            weight = null;
        }
        names = new String[shapes];
        amounts = new float[shapes];
        deltas = new float[shapes][size * 6];
        for (int i = 0; i < shapes; i++) {
            names[i] = in.readUTF();
            for (int j = 0; j < deltas[i].length; j++) deltas[i][j] = in.readFloat();
        }
    }

    float sole(float[] m) {
        // Camera passes and the item attachment share the same leg rotation.
        if (m[1] == soleX && m[5] == soleY && m[9] == soleZ) return lowest + m[13];
        soleX = m[1];
        soleY = m[5];
        soleZ = m[9];
        float low = -Float.MAX_VALUE;
        for (int i = 0; i < mesh.positions.limit(); i += 3) {
            // Only the lower leg is rigid; use bind data even after a frame was skinned.
            float y = rest == null ? mesh.positions.get(i + 1) : rest[i * 2 + 1];
            if (y < 20) continue;
            float x = rest == null ? mesh.positions.get(i) : rest[i * 2];
            float z = rest == null ? mesh.positions.get(i + 2) : rest[i * 2 + 2];
            low = Math.max(low, FantasyPose.transform(m, 1, x, y, z));
        }
        lowest = low;
        return low + m[13];
    }

    private void deform(FantasyPose pose) {
        boolean changed = false;
        for (int i = 0; i < names.length; i++) {
            float value = pose.shape(names[i], name.equals("PackTail"));
            changed |= value != amounts[i];
            amounts[i] = value;
        }
        if (!changed && bone >= 0) return;
        mesh.positions.clear();
        mesh.normals.clear();
        for (int i = 0, v = 0; i < rest.length; i += 6, v++) {
            System.arraycopy(rest, i, vector, 0, 6);
            for (int k = 0; k < amounts.length; k++) {
                if (amounts[k] == 0) continue;
                for (int j = 0; j < 6; j++) vector[j] += amounts[k] * deltas[k][i + j];
            }
            if (bone < 0) {
                float[] a = pose.matrix[joints[v * 2]];
                float[] b = pose.matrix[joints[v * 2 + 1]];
                float t = weight[v];
                for (int j = 0; j < 3; j++) {
                    float p = FantasyPose.transform(a, j, vector[0], vector[1], vector[2]) + a[12 + j];
                    float n = FantasyPose.transform(a, j, vector[3], vector[4], vector[5]);
                    if (t > 0) {
                        p += t * (FantasyPose.transform(b, j, vector[0], vector[1], vector[2]) + b[12 + j] - p);
                        n += t * (FantasyPose.transform(b, j, vector[3], vector[4], vector[5]) - n);
                    }
                    mesh.positions.put(p);
                    mesh.normals.put(n);
                }
            } else {
                mesh.positions.put(vector, 0, 3);
                mesh.normals.put(vector, 3, 3);
            }
        }
        mesh.positions.flip();
        mesh.normals.flip();
    }

    void render(FantasyPose pose, FloatBuffer matrix, long ticks) {
        if (rest != null) deform(pose);
        GL11.glPushMatrix();
        try {
            if (bone >= 0) {
                matrix.clear();
                matrix.put(pose.matrix[bone]);
                matrix.flip();
                GL11.glMultMatrix(matrix);
            }
            if (name.equals("Window")) ModelBackpack.renderWindow(1, ticks, mesh);
            else mesh.draw(name.equals("Clear"));
        } finally {
            GL11.glPopMatrix();
        }
    }
}
