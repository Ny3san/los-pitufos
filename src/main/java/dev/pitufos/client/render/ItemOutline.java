package dev.pitufos.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.pitufos.client.memory.Layers;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/** A line around an item: eight copies in one colour, a little behind it, each moved some pixels another way. */
public final class ItemOutline {
    private static final int WAYS = 8;
    private static final float RANGE = 16;
    /** One per item atlas, so it stays at three or so. */
    private static final Map<Identifier, RenderType> TYPES = new HashMap<>();

    private static final int VERTEX = 24;
    private static final Vector3f AT = new Vector3f();
    /** Off-heap, as big as the biggest item so far. */
    private static long vertices;
    private static int capacity;

    static { Layers.onRelease(Layers.Layer.WORLD, ItemOutline::release); }

    private static RenderType type(Identifier texture) {
        return TYPES.computeIfAbsent(texture, t -> RenderType.create("pitufos_item_outline", RenderSetup.builder(ItemGlint.OUTLINE).withTexture("Sampler0", t).createRenderSetup()));
    }

    private static boolean far(PoseStack pose) {
        var m = pose.last().pose();
        return m.m30() * m.m30() + m.m31() * m.m31() + m.m32() * m.m32() > RANGE * RANGE;
    }

    private static int color(int rgb, int way) { return rgb & 0xFFFFFF | way * 32 << 24; }

    public static void quads(PoseStack pose, SubmitNodeCollector out, List<BakedQuad> quads, int rgb) {
        if (quads.isEmpty() || far(pose)) return;
        out.submitCustomGeometry(pose, type(quads.get(0).materialInfo().sprite().atlasLocation()), (p, v) -> {
            int count = quads.size() * 4;
            transform(p, quads, rgb);
            for (int way = 0; way < WAYS; way++) copy(v, count, way);
        });
    }

    /** The copies differ only in the alpha byte, so the vertices are worked out once, in the layout of POSITION_TEX_COLOR. */
    private static void transform(PoseStack.Pose p, List<BakedQuad> quads, int rgb) {
        reserve(quads.size() * 4);
        int color = abgr(rgb);
        long to = vertices;
        for (int q = 0; q < quads.size(); q++) {
            BakedQuad quad = quads.get(q);
            for (int i = 0; i < 4; i++, to += VERTEX) {
                p.pose().transformPosition(quad.position(i), AT);
                long uv = quad.packedUV(i);
                MemoryUtil.memPutFloat(to, AT.x);
                MemoryUtil.memPutFloat(to + 4, AT.y);
                MemoryUtil.memPutFloat(to + 8, AT.z);
                MemoryUtil.memPutInt(to + 12, (int) (uv >> 32));
                MemoryUtil.memPutInt(to + 16, (int) uv);
                MemoryUtil.memPutInt(to + 20, color);
            }
        }
    }

    private static void reserve(int count) {
        if (count * VERTEX <= capacity) return;
        release();
        vertices = MemoryUtil.nmemAllocChecked(count * VERTEX);
        capacity = count * VERTEX;
    }

    private static int abgr(int rgb) { return (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF; }

    /** Solid faces, four corners each. {@code corners} gives six numbers per corner, first where the camera sees it. */
    public static void mesh(PoseStack pose, SubmitNodeCollector out, Supplier<int[]> faces, Function<PoseStack.Pose, float[]> corners, int rgb) {
        if (far(pose)) return;
        out.submitCustomGeometry(pose, type(SwordTrail.WHITE), (p, v) -> {
            float[] at = corners.apply(p);
            int[] quads = faces.get(); // read from the file by the line above
            reserve(quads.length);
            long to = vertices;
            for (int i = 0; i < quads.length; i++, to += VERTEX) {
                int o = quads[i] * 6;
                MemoryUtil.memPutFloat(to, at[o]);
                MemoryUtil.memPutFloat(to + 4, at[o + 1]);
                MemoryUtil.memPutFloat(to + 8, at[o + 2]);
                MemoryUtil.memPutFloat(to + 12, 0.5f);
                MemoryUtil.memPutFloat(to + 16, 0.5f);
                MemoryUtil.memPutInt(to + 20, abgr(rgb));
            }
            for (int way = 0; way < WAYS; way++) copy(v, quads.length, way);
        });
    }

    private static void copy(VertexConsumer v, int count, int way) {
        long end = vertices + (long) count * VERTEX;
        for (long at = vertices; at < end; at += VERTEX) MemoryUtil.memPutByte(at + 23, (byte) (way * 32));
        if (v instanceof RawVertices raw && raw.pitufos$append(DefaultVertexFormat.POSITION_TEX_COLOR, vertices, count)) return;
        for (long at = vertices; at < end; at += VERTEX) {
            int c = MemoryUtil.memGetInt(at + 20);
            v.addVertex(MemoryUtil.memGetFloat(at), MemoryUtil.memGetFloat(at + 4), MemoryUtil.memGetFloat(at + 8))
                .setUv(MemoryUtil.memGetFloat(at + 12), MemoryUtil.memGetFloat(at + 16)).setColor(c & 0xFF, c >> 8 & 0xFF, c >> 16 & 0xFF, c >>> 24);
        }
    }

    private static void release() {
        MemoryUtil.nmemFree(vertices);
        vertices = 0;
        capacity = 0;
    }

    /** Shields and tridents: boxes without holes, so any solid texture does. */
    public static void model(PoseStack pose, SubmitNodeCollector out, Model<?> model, int rgb) {
        if (far(pose)) return;
        out.submitCustomGeometry(pose, type(SwordTrail.WHITE), (p, v) -> {
            PoseStack stack = new PoseStack();
            stack.last().set(p);
            for (int way = 0; way < WAYS; way++) model.renderToBuffer(stack, v, 0, 0, color(rgb, way));
        });
    }

    private ItemOutline() {}
}
