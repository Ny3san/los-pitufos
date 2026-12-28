package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.modules.visual.ItemShader;
import dev.pitufos.client.render.ItemGlint;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ThrownTridentRenderer.class)
public class ThrownTridentRendererMixin {
    @WrapOperation(method = "submit",
        at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityGlint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pitufos$accentGlint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.entityGlint() : vanilla.call();
    }
}
