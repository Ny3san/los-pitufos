package dev.pitufos.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;

/** A line around an item: eight copies in one colour, a little behind it, each moved some pixels another way. */
public final class ItemOutline {
    private static final int WAYS = 8;
    private static final float RANGE = 16;
    /** One per item atlas, so it stays at three or so. */
    private static final Map<Identifier, RenderType> TYPES = new HashMap<>();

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
            for (int way = 0; way < WAYS; way++) {
                int color = color(rgb, way);
                for (int i = 0; i < quads.size(); i++) quad(p, v, quads.get(i), color);
            }
        });
    }

    private static void quad(PoseStack.Pose p, VertexConsumer v, BakedQuad quad, int color) {
        for (int i = 0; i < 4; i++) {
            var at = quad.position(i);
            long uv = quad.packedUV(i);
            v.addVertex(p, at.x(), at.y(), at.z()).setUv(Float.intBitsToFloat((int) (uv >> 32)), Float.intBitsToFloat((int) uv)).setColor(color);
        }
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
