package dev.pitufos.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.PitufosClient;
import java.util.Arrays;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The ribbon behind a blade in first person. */
public final class SwordTrail {
    public static final Identifier WHITE = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "textures/white.png");

    /** The last positions of both ends of the blade, in the space the hands are drawn in. */
    private final float[] ribbon = new float[64 * 6];
    private final long[] times = new long[64];
    private final Vector3f point = new Vector3f();
    private int next;

    public void clear() { Arrays.fill(times, 0); }

    /** Both ends of the blade in the middle of a vanilla sword. */
    public static void vanillaBlade(Matrix4f matrix, PoseStack pose, boolean left) {
        matrix.set(pose.last().pose()).translate((left ? -1.13f : 1.13f) / 16, 0.2f, 0.07f).rotateXYZ(0, (float) Math.toRadians(left ? 90 : -90), (float) Math.toRadians(left ? -25 : 25)).scale(0.68f);
    }

    /** Adds the blade of this frame while it moves, and draws what is left of the last ones. */
    public void draw(SubmitNodeCollector out, Matrix4f matrix, float baseX, float baseY, float tipX, float tipY, boolean moving, long age, int glow, float strength) {
        long now = System.nanoTime();
        if (moving) {
            int o = next * 6;
            store(o, matrix.transformPosition(baseX, baseY, 0, point));
            store(o + 3, matrix.transformPosition(tipX, tipY, 0, point));
            times[next] = now;
            next = (next + 1) % times.length;
        }
        if (now - times[(next + times.length - 1) % times.length] > age) return;
        int newest = next;
        out.order(1).submitCustomGeometry(new PoseStack(), RenderTypes.debugQuads(), (p, v) -> {
            for (int i = 1; i < times.length; i++) {
                int a = (newest + times.length - i) % times.length, b = (newest + times.length - i - 1) % times.length;
                if (now - times[b] > age || times[a] - times[b] > 100_000_000L || times[a] < times[b]) return;
                int near = Colors.mulAlpha(glow | 0xFF000000, strength * (1 - (float) (now - times[a]) / age)), far = Colors.mulAlpha(glow | 0xFF000000, strength * (1 - (float) (now - times[b]) / age));
                corner(p, v, a * 6, near & 0xFFFFFF);
                corner(p, v, a * 6 + 3, near);
                corner(p, v, b * 6 + 3, far);
                corner(p, v, b * 6, far & 0xFFFFFF);
            }
        });
    }

    private void store(int o, Vector3f at) {
        ribbon[o] = at.x;
        ribbon[o + 1] = at.y;
        ribbon[o + 2] = at.z;
    }

    private void corner(PoseStack.Pose p, VertexConsumer v, int o, int color) {
        v.addVertex(p, ribbon[o], ribbon[o + 1], ribbon[o + 2]).setColor(color);
    }
}
