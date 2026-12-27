package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * A knife made of strips: cross sections along a line, joined by flat faces. One unit is a pixel of a vanilla
 * item. The blade points to +x, its edge to -y, and 0, 0 is where it meets the handle.
 */
final class KnifeModel {
    static final int BLADE = 0, EDGE = 1, GRIP = 2, METAL = 3;
    /** Per face: four corners, the normal and the colour. */
    private static final int FACE = 16;

    private float[] faces = new float[FACE * 64];
    private int count;

    /** Sections of {x, y, direction in degrees, top, bottom, half thickness at the top, at the bottom}. */
    KnifeModel strip(int color, float[]... sections) {
        float[][] corners = new float[sections.length][];
        for (int i = 0; i < sections.length; i++) {
            float[] s = sections[i];
            float nx = (float) -Math.sin(Math.toRadians(s[2])), ny = (float) Math.cos(Math.toRadians(s[2]));
            float ux = s[0] + nx * s[3], uy = s[1] + ny * s[3], dx = s[0] + nx * s[4], dy = s[1] + ny * s[4];
            corners[i] = new float[] {ux, uy, s[5], dx, dy, s[6], dx, dy, -s[6], ux, uy, -s[5]}; // around the section
        }
        for (int i = 1; i < corners.length; i++)
            for (int side = 0; side < 4; side++) face(color, corners[i - 1], side, corners[i - 1], (side + 1) % 4, corners[i], (side + 1) % 4, corners[i], side);
        cap(color, corners[0]);
        cap(color, corners[corners.length - 1]);
        return this;
    }

    private void cap(int color, float[] c) { face(color, c, 0, c, 1, c, 2, c, 3); }

    private void face(int color, float[] a, int ai, float[] b, int bi, float[] c, int ci, float[] d, int di) {
        if ((count + 1) * FACE > faces.length) faces = Arrays.copyOf(faces, faces.length * 2);
        int o = count++ * FACE;
        System.arraycopy(a, ai * 3, faces, o, 3);
        System.arraycopy(b, bi * 3, faces, o + 3, 3);
        System.arraycopy(c, ci * 3, faces, o + 6, 3);
        System.arraycopy(d, di * 3, faces, o + 9, 3);
        // the diagonals also give the normal of a face with two corners in one place
        float px = faces[o + 6] - faces[o], py = faces[o + 7] - faces[o + 1], pz = faces[o + 8] - faces[o + 2];
        float qx = faces[o + 9] - faces[o + 3], qy = faces[o + 10] - faces[o + 4], qz = faces[o + 11] - faces[o + 5];
        float nx = py * qz - pz * qy, ny = pz * qx - px * qz, nz = px * qy - py * qx;
        float length = Math.max(1e-6f, (float) Math.sqrt(nx * nx + ny * ny + nz * nz));
        faces[o + 12] = nx / length;
        faces[o + 13] = ny / length;
        faces[o + 14] = nz / length;
        faces[o + 15] = color;
    }

    void emit(PoseStack.Pose p, VertexConsumer v, int[] palette, int light) {
        for (int o = 0; o < count * FACE; o += FACE) {
            int color = palette[(int) faces[o + 15]];
            for (int k = o; k < o + 12; k += 3)
                v.addVertex(p, faces[k], faces[k + 1], faces[k + 2]).setColor(color).setUv(faces[k] / 16, faces[k + 1] / 16)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, faces[o + 12], faces[o + 13], faces[o + 14]);
        }
    }

    // ---- the knives

    private static float[] at(double x, double y, double direction, double top, double bottom, double zTop, double zBottom) {
        return new float[] {(float) x, (float) y, (float) direction, (float) top, (float) bottom, (float) zTop, (float) zBottom};
    }

    static KnifeModel butterflyBlade() {
        return new KnifeModel()
            .strip(BLADE, at(-1, 0, 0, 0.9, -0.5, 0.28, 0.28), at(9, 0, 0, 1.1, -0.3, 0.28, 0.28), at(11.5, 0, 0, 0.7, -0.3, 0.2, 0.2), at(13.5, 0, 0, -0.45, -0.5, 0.05, 0.05))
            .strip(EDGE, at(1, 0, 0, -0.3, -1.1, 0.28, 0.02), at(9, 0, 0, -0.3, -1.1, 0.28, 0.02), at(11.5, 0, 0, -0.3, -1, 0.2, 0.02), at(13.5, 0, 0, -0.5, -0.55, 0.05, 0.02))
            .strip(METAL, at(-0.5, 0, 0, 0.5, -0.5, 1.15, 1.15), at(0.5, 0, 0, 0.5, -0.5, 1.15, 1.15));
    }

    /** One of the two handles, beside the middle line. */
    static KnifeModel butterflyHandle(int side) {
        double low = side > 0 ? 0.05 : -1.5, high = side > 0 ? 1.5 : -0.05;
        KnifeModel m = new KnifeModel().strip(GRIP, at(0.6, 0, 0, high, low, 0.95, 0.95), at(-9.5, 0, 0, high, low, 0.95, 0.95), at(-10.6, 0, 0, high * 0.8, low * 0.8, 0.7, 0.7));
        for (int i = 0; i < 4; i++) m.strip(METAL, at(-2 - i * 2, 0, 0, high * 0.8, low * 0.8, 1.02, 1.02), at(-3 - i * 2, 0, 0, high * 0.8, low * 0.8, 1.02, 1.02));
        return m;
    }

    static KnifeModel karambit() {
        KnifeModel m = new KnifeModel();
        float[][] ring = new float[17][];
        for (int i = 0; i < ring.length; i++) {
            double a = Math.PI * 2 * i / (ring.length - 1);
            ring[i] = at(-11 + 1.9 * Math.cos(a), 0.2 + 1.9 * Math.sin(a), Math.toDegrees(a) - 90, 0.5, -0.5, 0.5, 0.5);
        }
        m.strip(METAL, ring);
        m.strip(GRIP, at(-9.2, 0.1, 0, 1, -1, 0.7, 0.7), at(-6, 0.4, 3, 1.25, -1.2, 0.85, 0.85), at(-3, 0.5, 0, 1.15, -1.05, 0.85, 0.85), at(0.5, 0.3, -5, 1.5, -1.4, 0.7, 0.7));
        for (double x : new double[] {-7, -2}) m.strip(METAL, at(x, 0.4, 0, 0.35, -0.35, 1, 1), at(x + 0.7, 0.4, 0, 0.35, -0.35, 1, 1));
        int steps = 12;
        float[][] body = new float[steps + 1][], edge = new float[steps + 1][];
        double x = 0.5, y = 0.3, length = 14.0 / steps;
        for (int i = 0; i <= steps; i++) {
            double part = (double) i / steps, direction = -5 - 78 * part * part - 12 * part, wide = 1.5 * Math.pow(1 - part, 0.7), z = 0.3 * (1 - part) + 0.03;
            body[i] = at(x, y, direction, wide, -wide * 0.25, z, z);
            edge[i] = at(x, y, direction, -wide * 0.25, -wide - 0.03, z, 0.02);
            x += Math.cos(Math.toRadians(direction)) * length;
            y += Math.sin(Math.toRadians(direction)) * length;
        }
        return m.strip(BLADE, body).strip(EDGE, edge);
    }

    static KnifeModel katana() {
        KnifeModel m = new KnifeModel();
        for (int i = 0; i < 8; i++) m.strip(i % 2 == 0 ? GRIP : METAL, at(-12 + i * 1.5, 0, 0, 0.8, -0.8, 0.6, 0.6), at(-10.5 + i * 1.5, 0, 0, 0.8, -0.8, 0.6, 0.6));
        m.strip(METAL, at(-12.6, 0, 0, 0.95, -0.95, 0.75, 0.75), at(-12, 0, 0, 0.95, -0.95, 0.75, 0.75));
        m.strip(METAL, at(0, 0, 0, 2, -2, 1.2, 1.2), at(0.5, 0, 0, 2, -2, 1.2, 1.2));
        int steps = 10;
        float[][] body = new float[steps + 2][], edge = new float[steps + 2][];
        for (int i = 0; i <= steps; i++) {
            double x = 0.5 + 24.0 * i / steps, y = 0.0035 * x * x, direction = Math.toDegrees(Math.atan(0.007 * x));
            body[i] = at(x, y, direction, 0.75, -0.25, 0.3, 0.3);
            edge[i] = at(x, y, direction, -0.25, -0.85, 0.3, 0.02);
        }
        body[steps + 1] = at(26.8, 2.9, 12, 0.35, 0.25, 0.04, 0.04);
        edge[steps + 1] = at(26.8, 2.9, 12, 0.25, 0.2, 0.04, 0.02);
        return m.strip(BLADE, body).strip(EDGE, edge);
    }
}
