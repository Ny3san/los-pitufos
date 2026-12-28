package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.modules.visual.ItemShader;
import dev.pitufos.client.render.ItemGlint;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.TridentSpecialRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(TridentSpecialRenderer.class)
public class TridentSpecialRendererMixin {
    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true)
    private boolean pitufos$everyItem(boolean foil) { return foil || ItemShader.everyItem(); }

    @WrapOperation(method = "submit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityGlint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pitufos$accentGlint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.entityGlint() : vanilla.call();
    }
}
