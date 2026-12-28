package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pitufos.client.modules.visual.ItemShader;
import dev.pitufos.client.render.ItemGlint;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Item Shader. In 1.21.11 every glint but the armor's comes from ItemRenderer, shields and tridents too. */
@Mixin(ItemRenderer.class)
public class ItemFeatureRendererMixin {
    @ModifyVariable(method = "renderItem", at = @At("HEAD"), argsOnly = true)
    private static FoilType pitufos$everyItem(FoilType foil, @Local(argsOnly = true) ItemDisplayContext context) {
        return foil == FoilType.NONE && context != ItemDisplayContext.GUI && ItemShader.everyItem() ? FoilType.STANDARD : foil;
    }

    @WrapOperation(method = {"getSpecialFoilBuffer", "getFoilBuffer", "getFoilRenderTypes"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType pitufos$glint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.glint() : vanilla.call();
    }

    @WrapOperation(method = {"getSpecialFoilBuffer", "getFoilBuffer", "getFoilRenderTypes"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;glintTranslucent()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType pitufos$glintTranslucent(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.glintTranslucent() : vanilla.call();
    }

    @WrapOperation(method = {"getFoilBuffer", "getFoilRenderTypes"}, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityGlint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private static RenderType pitufos$entityGlint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.entityGlint() : vanilla.call();
    }
}
