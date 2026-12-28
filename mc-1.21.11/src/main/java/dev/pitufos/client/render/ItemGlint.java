package dev.pitufos.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.pitufos.client.PitufosClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.LayeringTransform;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import org.joml.Matrix4f;

/** Custom accent-coloured glint that replaces the vanilla purple enchantment shine. */
public final class ItemGlint {
    private static final Identifier ACCENT_TEX_ID = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "dynamic/accent_glint");
    private static DynamicTexture texture;
    private static int lastTint;

    /** Adds light without ever clipping to white. */
    private static final BlendFunction SCREEN = new BlendFunction(SourceFactor.ONE, DestFactor.ONE_MINUS_SRC_COLOR, SourceFactor.ZERO, DestFactor.ONE);
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "pipeline/item_glint"))
        .withVertexShader(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "core/item_glint"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "core/item_glint"))
        .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
        .withUniform("Projection", UniformType.UNIFORM_BUFFER)
        .withUniform("Fog", UniformType.UNIFORM_BUFFER)
        .withSampler("Sampler0")
        .withCull(false)
        .withBlend(SCREEN)
        .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
        .withDepthTestFunction(DepthTestFunction.EQUAL_DEPTH_TEST)
        .withDepthWrite(false)
        .build();

    /** For {@link ItemOutline}. */
    static final RenderPipeline OUTLINE = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "pipeline/item_outline"))
        .withVertexShader(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "core/item_outline"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "core/item_outline"))
        .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
        .withUniform("Projection", UniformType.UNIFORM_BUFFER)
        .withUniform("Globals", UniformType.UNIFORM_BUFFER)
        .withSampler("Sampler0")
        .withCull(false)
        .withBlend(BlendFunction.TRANSLUCENT)
        .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
        .withDepthWrite(false)
        .build();

    private static float speed = 1, phase;
    private static long last;

    // shortcut: the usual atlas sizes, a pack with a bigger atlas gets wider streaks
    private static final RenderType ITEM = RenderType.create("pitufos_glint", setup(64, 32).createRenderSetup());
    private static final RenderType ITEM_TRANSLUCENT = RenderType.create("pitufos_glint_translucent",
        setup(64, 32).setOutputTarget(OutputTarget.ITEM_ENTITY_TARGET).createRenderSetup());
    private static final RenderType ENTITY = RenderType.create("pitufos_entity_glint", setup(2, 2).createRenderSetup());
    private static final RenderType SHIELD = RenderType.create("pitufos_shield_glint", setup(24, 12).createRenderSetup());
    private static final RenderType ARMOR_ENTITY = RenderType.create("pitufos_armor_entity_glint",
        setup(3, 1.5f).setLayeringTransform(LayeringTransform.VIEW_OFFSET_Z_LAYERING).createRenderSetup());

    private static RenderSetup.RenderSetupBuilder setup(float u, float v) {
        return RenderSetup.builder(PIPELINE).withTexture("Sampler0", ACCENT_TEX_ID)
            .setTextureTransform(new TextureTransform("pitufos_glint_flow", () -> new Matrix4f().translation(flow(), 0, 0).scale(u, v, 1)));
    }

    /** Adds up, so a new speed goes on from the same place. The pattern repeats every 2. */
    private static float flow() {
        long now = Util.getMillis();
        phase = (phase + Math.min(now - last, 1000) * 0.0008f * speed) % 2;
        last = now;
        return -phase;
    }

    /** Every tick: the colour, and intensity and speed as 0 to 1 and up. */
    public static void update(int rgb, float intensity, float flowSpeed) {
        speed = flowSpeed;
        int tint = Math.round(intensity * 255) << 24 | rgb & 0xFFFFFF;
        if (texture == null) {
            texture = new DynamicTexture("pitufos_accent_glint", 1, 1, true);
            Minecraft.getInstance().getTextureManager().register(ACCENT_TEX_ID, texture);
            // 1.21.11 draws its fixed buffers in this order: after the items, whose depth the glow needs
            var buffers = Minecraft.getInstance().renderBuffers().bufferSource().fixedBuffers;
            for (RenderType type : new RenderType[] {ITEM, ITEM_TRANSLUCENT, ENTITY, SHIELD, ARMOR_ENTITY}) buffers.put(type, new ByteBufferBuilder(type.bufferSize()));
        } else if (tint == lastTint) return;
        lastTint = tint;
        texture.getPixels().setPixelABGR(0, 0, ARGB.toABGR(tint));
        texture.upload();
    }

    public static RenderType glint() { return ITEM; }
    public static RenderType glintTranslucent() { return ITEM_TRANSLUCENT; }
    public static RenderType entityGlint() { return ENTITY; }
    public static RenderType shieldGlint() { return SHIELD; }
    public static RenderType armorEntityGlint() { return ARMOR_ENTITY; }

    private ItemGlint() {}
}
