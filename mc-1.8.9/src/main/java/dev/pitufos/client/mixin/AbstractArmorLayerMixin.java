package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pitufos.client.modules.visual.Performance;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.living.LivingEntity;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Render Optimizer "Transparent Armor", and the armor part of Performance "No Enchant Glint". */
@Mixin(AbstractArmorLayer.class)
abstract class AbstractArmorLayerMixin {
    @Unique private static final String RENDER = "renderArmor(Lnet/minecraft/entity/living/LivingEntity;FFFFFFFI)V";
    @Shadow private float alpha;

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
    private void pitufos$fade(LivingEntity wearer, float progress, float speed, float partial, float bob, float yaw, float pitch, float scale, int slot, CallbackInfo ci) {
        if (PlayerESP.outlining) { // the shape of the texture in the color of the outline
            GlStateManager.enableTexture();
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL13.GL_COMBINE);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_RGB, GL11.GL_REPLACE);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_RGB, GL13.GL_PRIMARY_COLOR);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_COMBINE_ALPHA, GL11.GL_REPLACE);
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL13.GL_SOURCE0_ALPHA, GL11.GL_TEXTURE);
            return;
        }
        alpha = RenderOptimizer.armorAlpha(wearer, slot);
        if (alpha == 0) ci.cancel();
        if (alpha == 0 || alpha == 1) return;
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.003f);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void pitufos$solid(CallbackInfo ci) {
        if (PlayerESP.outlining) {
            GL11.glTexEnvi(GL11.GL_TEXTURE_ENV, GL11.GL_TEXTURE_ENV_MODE, GL11.GL_MODULATE);
            GlStateManager.disableTexture();
            return;
        }
        if (alpha == 1) return;
        alpha = 1;
        GlStateManager.disableBlend();
        GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
        GlStateManager.color4f(1, 1, 1, 1);
    }

    @WrapWithCondition(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;color4f(FFFF)V"))
    private boolean pitufos$oneColor(float r, float g, float b, float a) { return !PlayerESP.outlining; }

    @ModifyExpressionValue(method = RENDER, at = @At(value = "INVOKE", target = "Lnet/minecraft/item/ItemStack;hasEnchantments()Z"))
    private boolean pitufos$noGlint(boolean enchanted) { return enchanted && !PlayerESP.outlining && alpha == 1 && !Performance.on(m -> m.noGlint); }
}
