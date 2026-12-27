package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.render.block.entity.ChestRenderer;
import net.minecraft.client.render.block.entity.EnderChestRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Render Optimizer "No Animation": closed lids. */
@Mixin({ChestRenderer.class, EnderChestRenderer.class})
abstract class ChestRendererMixin {
    @ModifyExpressionValue(method = {"render(Lnet/minecraft/block/entity/ChestBlockEntity;DDDFI)V", "render(Lnet/minecraft/block/entity/EnderChestBlockEntity;DDDFI)V"},
        at = {@At(value = "FIELD", target = "Lnet/minecraft/block/entity/ChestBlockEntity;animationProgress:F"),
            @At(value = "FIELD", target = "Lnet/minecraft/block/entity/ChestBlockEntity;lastAnimationProgress:F"),
            @At(value = "FIELD", target = "Lnet/minecraft/block/entity/EnderChestBlockEntity;animationProgress:F"),
            @At(value = "FIELD", target = "Lnet/minecraft/block/entity/EnderChestBlockEntity;lastAnimationProgress:F")})
    private float pitufos$closed(float open) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : open; }
}
