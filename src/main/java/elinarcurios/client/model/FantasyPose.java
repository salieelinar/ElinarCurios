package elinarcurios.client.model;

import net.minecraft.client.model.ModelBiped;
import net.minecraft.client.model.ModelRenderer;

/** Column-major transforms from bind-space biped pixels to the current Minecraft player pose. */
final class FantasyPose {

    static final int BODY = 0, HEAD = 1, LEFT_ARM = 2, RIGHT_ARM = 3, LEFT_LEG = 4, RIGHT_LEG = 5;
    final float[][] pivot = new float[6][3];
    final float[][] matrix = new float[6][16];
    private final boolean stellar;
    private float armL, armR, legL, legR, tilt, headLift, liftL, liftR;

    FantasyPose(boolean stellar) {
        this.stellar = stellar;
    }

    private static float unit(float t) {
        return Math.min(1, Math.max(0, t));
    }

    private static float limit(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    void update(ModelBiped biped) {
        ModelRenderer body = biped.bipedBody;
        float lean = body.rotateAngleX * .70F;
        joint(BODY, lean, body.rotateAngleY, body.rotateAngleZ, 0);
        if (biped.isSneak) matrix[BODY][14] += 2.4F;

        ModelRenderer head = biped.bipedHead;
        float pitch = limit(head.rotateAngleX, -.33F, .38F);
        tilt = pitch - lean;
        headLift = Math.max(0, 109 * Math.abs((float) Math.sin(tilt)) - 4);
        joint(HEAD, pitch, limit(head.rotateAngleY, -1.12F, 1.12F), head.rotateAngleZ, -headLift * .024F);
        armL = arm(LEFT_ARM, biped.bipedLeftArm, biped.aimedBow, false);
        armR = arm(RIGHT_ARM, biped.bipedRightArm, biped.aimedBow, biped.heldItemRight != 0 || biped.onGround > 0);
        liftL = Math.abs(biped.bipedLeftArm.rotateAngleZ);
        liftR = Math.abs(biped.bipedRightArm.rotateAngleZ);
        legL = leg(LEFT_LEG, biped.bipedLeftLeg, biped.isRiding);
        legR = leg(RIGHT_LEG, biped.bipedRightLeg, biped.isRiding);
    }

    private float arm(int id, ModelRenderer arm, boolean aimed, boolean using) {
        float pitch = arm.rotateAngleX;
        if (!aimed && !using) pitch *= stellar ? .88F : .73F;
        pitch = limit(pitch, -2.65F, stellar ? .67F : .52F);
        float spread = arm.rotateAngleZ;
        if (!stellar && !aimed) {
            spread += (id == LEFT_ARM ? -1 : 1) * .27F * Math.max(0, -pitch);
        }
        joint(id, pitch, arm.rotateAngleY, spread, 0);
        return pitch;
    }

    private float leg(int id, ModelRenderer leg, boolean riding) {
        float angle = riding ? leg.rotateAngleX
            : (stellar ? limit(.78F * leg.rotateAngleX, -.91F, .74F) : limit(.55F * leg.rotateAngleX, -.57F, .37F));
        joint(id, angle, leg.rotateAngleY, leg.rotateAngleZ, 0);
        return angle;
    }

    // Preserve the suit's own shoulder span and leg length. Vanilla angles
    // already include torso yaw when swinging and the crouching arm offset.
    private void joint(int joint, float rx, float ry, float rz, float dy) {
        float sx = (float) Math.sin(rx), cx = (float) Math.cos(rx);
        float sy = (float) Math.sin(ry), cy = (float) Math.cos(ry);
        float sz = (float) Math.sin(rz), cz = (float) Math.cos(rz);
        float[] p = pivot[joint], m = matrix[joint], parent = matrix[BODY];
        float x = p[0], y = p[1], z = p[2];
        m[0] = cz * cy;
        m[1] = sz * cy;
        m[2] = -sy;
        m[4] = cz * sy * sx - sz * cx;
        m[5] = sz * sy * sx + cz * cx;
        m[6] = cy * sx;
        m[8] = cz * sy * cx + sz * sx;
        m[9] = sz * sy * cx - cz * sx;
        m[10] = cy * cx;
        for (int i = 0; i < 3; i++) {
            float target = joint == BODY ? p[i] : transform(parent, i, x, y, z) + parent[12 + i];
            m[12 + i] = target - transform(m, i, x, y, z);
        }
        m[13] += dy;
        m[15] = 1;
    }

    static float transform(float[] m, int i, float x, float y, float z) {
        return m[i] * x + m[i + 4] * y + m[i + 8] * z;
    }

    void ground(float bottom) {
        for (float[] m : matrix) m[13] += 24 - bottom;
    }

    /** Same corrective shapes as the fitted GLBs, driven by live limb angles. */
    float shape(String name, boolean carried) {
        switch (name) {
            case "SweepL":
                return unit((armL - .015F) * 1.65F);
            case "SweepR":
                return unit((armR - .015F) * 1.65F);
            case "Stride":
                return unit((Math.max(legL, legR) - .075F) * 2.15F);
            case "TuckL":
                return unit((liftL - .78F) * 2.6F);
            case "TuckR":
                return unit((liftR - .78F) * 2.6F);
            case "Sweep":
                float back = Math.max(armL, armR);
                return carried ? unit((back - .18F) * 1.94F) : unit((back - .018F) * 1.55F);
            case "Tuck":
                return unit(((float) Math.sin(liftL * .5F) - .65F) * 4);
            case "Glide":
                return unit((-tilt - .025F) * 15);
            case "CollarSlide":
                return unit((74 * tilt - headLift) / 2.5F);
            default:
                throw new IllegalArgumentException("Unknown corrective shape " + name);
        }
    }
}
