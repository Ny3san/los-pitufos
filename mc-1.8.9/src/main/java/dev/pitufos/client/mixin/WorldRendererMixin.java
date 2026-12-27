package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.pipeline.RenderTarget;
import net.minecraft.client.render.world.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WorldRenderer.class)
abstract class WorldRendererMixin {
    @Shadow private RenderTarget entityOutlineRenderTarget;

    @ModifyArg(method = "loadEntityOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/resource/Identifier;<init>(Ljava/lang/String;)V"))
    private String pitufos$aura(String vanilla) { return PlayerESP.aura() ? "shaders/post/pitufos_aura.json" : vanilla; }

    @ModifyReturnValue(method = "shouldRenderEntityOutlines", at = @At("RETURN"))
    private boolean pitufos$glow(boolean spectator) { return spectator || PlayerESP.glows() && entityOutlineRenderTarget != null; }

    /** In the outline pass (the second of the two calls) the range of the module counts. */
    @ModifyExpressionValue(method = "renderEntities", at = @At(value = "INVOKE", ordinal = 1, target = "Lnet/minecraft/entity/Entity;shouldRender(DDD)Z"))
    private boolean pitufos$glowRange(boolean near) { return near || PlayerESP.glows(); }

    /** The shader of the aura reads two textures and leaves the one of the light empty. */
    @Inject(method = "renderEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/PostChain;process(F)V", shift = At.Shift.AFTER))
    private void pitufos$light(CallbackInfo ci) { Minecraft.getInstance().gameRenderer.enableLightMap(); }

    @Inject(method = "renderMiningProgress", at = @At("HEAD"), cancellable = true)
    private void pitufos$noCracks(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.noAnimation)) ci.cancel(); }
}
