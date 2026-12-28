package dev.pitufos.client.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.PrimitiveTopology;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.config.GuiSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** Custom accent-coloured glint that replaces the vanilla purple enchantment shine. */
public final class ItemGlint {
    private static final Identifier ACCENT_TEX_ID = Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "dynamic/accent_glint");
    private static DynamicTexture accentTexture;
    private static int lastAccent;

    private static final RenderPipeline PIPELINE = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
        .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.MATRICES_PROJECTION)
        .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.FOG)
        .withLocation(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "pipeline/item_glint"))
        .withVertexShader("core/glint")
        .withFragmentShader(Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "core/item_glint"))
        .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
        .withCull(false)
        .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
        .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
        .withPrimitiveTopology(PrimitiveTopology.QUADS)
        .withDepthStencilState(new DepthStencilState(CompareOp.EQUAL, false))
        .build();

    private static final RenderType ITEM = RenderType.create("pitufos_glint",
        RenderSetup.builder(PIPELINE)
            .withTexture("Sampler0", ACCENT_TEX_ID)
            .setTextureTransform(TextureTransform.GLINT_TEXTURING)
            .createRenderSetup());

    private static final RenderType ITEM_TRANSLUCENT = RenderType.create("pitufos_glint_translucent",
        RenderSetup.builder(PIPELINE)
            .withTexture("Sampler0", ACCENT_TEX_ID)
            .setTextureTransform(TextureTransform.GLINT_TEXTURING)
            .sortOnUpload()
            .setOutputTarget(net.minecraft.client.renderer.rendertype.OutputTarget.ITEM_ENTITY_TARGET)
            .createRenderSetup());

    private static final RenderType ENTITY = RenderType.create("pitufos_entity_glint",
        RenderSetup.builder(PIPELINE)
            .withTexture("Sampler0", ACCENT_TEX_ID)
            .setTextureTransform(TextureTransform.ENTITY_GLINT_TEXTURING)
            .createRenderSetup());

    private static final RenderType ARMOR_ENTITY = RenderType.create("pitufos_armor_entity_glint",
        RenderSetup.builder(PIPELINE)
            .withTexture("Sampler0", ACCENT_TEX_ID)
            .setTextureTransform(TextureTransform.ARMOR_ENTITY_GLINT_TEXTURING)
            .createRenderSetup());

    /** Call once per frame to keep the accent texture in sync with the chosen colour. */
    public static void tick(int argb) {
        int col = argb | 0xFF000000;
        if (col == lastAccent && accentTexture != null) return;
        lastAccent = col;
        ensureTexture();
        accentTexture.getPixels().setPixelABGR(0, 0, ARGB.toABGR(col));
        accentTexture.upload();
    }

    public static void tick() { tick(GuiSettings.accent(GuiSettings.THEME.index())); }

    private static void ensureTexture() {
        if (accentTexture != null) return;
        accentTexture = new DynamicTexture("pitufos_accent_glint", 1, 1, true);
        int accent = GuiSettings.accent(GuiSettings.THEME.index()) | 0xFF000000;
        accentTexture.getPixels().setPixelABGR(0, 0, ARGB.toABGR(accent));
        accentTexture.upload();
        Minecraft.getInstance().getTextureManager().register(ACCENT_TEX_ID, accentTexture);
    }

    public static RenderType glint() { return ITEM; }
    public static RenderType glintTranslucent() { return ITEM_TRANSLUCENT; }
    public static RenderType entityGlint() { return ENTITY; }
    public static RenderType armorEntityGlint() { return ARMOR_ENTITY; }

    private ItemGlint() {}
}
