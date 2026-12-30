package dev.pitufos.client.modules.visual;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.render.RawVertices;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.lwjgl.system.MemoryUtil;

/** Hands a {@link CosmeticModel} to the game in one block: a call per corner took longer than working the corners out. */
final class ModelVertices {
    private static final int FULL_LIGHT = 0xF000F0, SOLID = 36, SHINE = 20;
    /** Off-heap, as big as the biggest model so far. */
    private static long buffer;
    private static int capacity;

    static { Layers.onRelease(Layers.Layer.WORLD, ModelVertices::release); }

    /** The model as its last {@code shade} saw it. {@code shine}: for a glint, which takes only place and texture. */
    static void draw(CosmeticModel m, PoseStack.Pose p, VertexConsumer v, int light, boolean shine) {
        float[] seen = m.seen, at = m.at;
        int turned = p.pose().determinant() < 0 ? 3 : 0; // a left hand is a mirror image, and the game lights a face by its winding
        if (v instanceof RawVertices raw) {
            int size = shine ? SHINE : SOLID, uv = shine ? 12 : 16;
            if (m.shownCount * size > capacity) {
                release();
                buffer = MemoryUtil.nmemAllocChecked(m.quads.length * SOLID);
                capacity = m.quads.length * SOLID;
            }
            long to = buffer;
            for (int i = 0; i < m.shownCount; i++, to += size) {
                int c = m.shown[i ^ turned], o = c * 6;
                MemoryUtil.memPutFloat(to, seen[o]);
                MemoryUtil.memPutFloat(to + 4, seen[o + 1]);
                MemoryUtil.memPutFloat(to + 8, seen[o + 2]);
                MemoryUtil.memPutFloat(to + uv, u(at, o));
                MemoryUtil.memPutFloat(to + uv + 4, v(at, o));
                if (shine) continue;
                int color = m.colors[c];
                MemoryUtil.memPutInt(to + 12, color & 0xFF00FF00 | (color & 0xFF) << 16 | color >> 16 & 0xFF);
                MemoryUtil.memPutInt(to + 24, OverlayTexture.NO_OVERLAY);
                MemoryUtil.memPutInt(to + 28, i < m.shownGlowFrom ? light : FULL_LIGHT);
                MemoryUtil.memPutInt(to + 32, whole(seen[o + 3]) | whole(seen[o + 4]) << 8 | whole(seen[o + 5]) << 16);
            }
            VertexFormat format = shine ? DefaultVertexFormat.POSITION_TEX : DefaultVertexFormat.ENTITY;
            if (m.shownCount == 0 || raw.pitufos$append(format, buffer, m.shownCount)) return;
        }
        // shader mods have their own format, and draw the model from the sun too: every face
        for (int i = 0; i < m.quads.length; i++) {
            int c = m.quads[i ^ turned], o = c * 6;
            v.addVertex(seen[o], seen[o + 1], seen[o + 2], m.colors[c], u(at, o), v(at, o), OverlayTexture.NO_OVERLAY, i < m.glowFrom ? light : FULL_LIGHT, seen[o + 3], seen[o + 4], seen[o + 5]);
        }
    }

    // the paint falls on a knife from the side; everything else is white
    private static float u(float[] at, int o) { return (at[o] + 0.7f * at[o + 2]) / 16; }
    private static float v(float[] at, int o) { return (at[o + 1] + 0.7f * at[o + 2]) / 16; }

    private static int whole(float normal) { return (int) (Math.max(-1, Math.min(1, normal)) * 127) & 0xFF; }

    private static void release() {
        MemoryUtil.nmemFree(buffer);
        buffer = 0;
        capacity = 0;
    }

    private ModelVertices() {}
}
