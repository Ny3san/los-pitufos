package dev.pitufos.dll.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same places as Fabric API. "method_62214" is the main pass, a lambda of addMainPass. Fabric API wraps the two profiler calls, so the hooks sit on their texts. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Inject(method = "method_62214", at = @At(value = "CONSTANT", args = "stringValue=submitEntities"))
    private void dll$entities(CallbackInfo ci, @Local PoseStack pose) { WorldRenderEvents.BEFORE_ENTITIES.invoker().render(new WorldRenderContext(pose)); }

    @Inject(method = "method_62214", at = @At(value = "CONSTANT", args = "stringValue=translucent"))
    private void dll$translucent(CallbackInfo ci, @Local PoseStack pose) { WorldRenderEvents.BEFORE_TRANSLUCENT.invoker().render(new WorldRenderContext(pose)); }

    @Inject(method = "method_62214", at = @At(value = "INVOKE:LAST", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void dll$end(CallbackInfo ci, @Local PoseStack pose) { WorldRenderEvents.END_MAIN.invoker().render(new WorldRenderContext(pose)); }
}
