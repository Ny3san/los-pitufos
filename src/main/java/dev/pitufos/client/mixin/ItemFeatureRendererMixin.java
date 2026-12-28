package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pitufos.client.render.ItemGlint;
import dev.pitufos.client.modules.visual.ItemShader;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Redirects the enchantment glint to our accent-coloured shader when ItemShader is on. */
@Mixin(ItemFeatureRenderer.class)
public class ItemFeatureRendererMixin {
    @ModifyExpressionValue(method = "prepareFoilSubmit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/feature/ItemFeatureRenderer$Submit;foilType()Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;"))
    private FoilType pitufos$everyItem(FoilType foil, @Local(argsOnly = true) ItemFeatureRenderer.Submit submit) {
        return foil == FoilType.NONE && submit.displayContext() != ItemDisplayContext.GUI && ItemShader.everyItem() ? FoilType.STANDARD : foil;
    }

    @WrapOperation(method = "getFoilBuffer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pitufos$glint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.glint() : vanilla.call();
    }

    @WrapOperation(method = "getFoilBuffer", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glintTranslucent()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pitufos$glintTranslucent(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.glintTranslucent() : vanilla.call();
    }
}
