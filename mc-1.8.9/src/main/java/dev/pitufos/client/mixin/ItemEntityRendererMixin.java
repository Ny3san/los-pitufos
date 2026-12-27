package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.Performance;
import net.minecraft.client.render.entity.ItemEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemEntityRenderer.class)
abstract class ItemEntityRendererMixin {
    @ModifyReturnValue(method = "scaledStackSize", at = @At("RETURN"))
    private int pitufos$single(int models) { return Performance.on(m -> m.singleDrops) ? 1 : models; }
}
