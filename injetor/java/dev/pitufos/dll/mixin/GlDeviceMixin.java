package dev.pitufos.dll.mixin;

import com.mojang.blaze3d.opengl.GlDevice;
import dev.pitufos.dll.Loading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A slow part of the reload, see {@link Loading#between}. */
@Mixin(GlDevice.class)
public class GlDeviceMixin {
    @Inject(method = "precompilePipeline", at = @At("HEAD"))
    private void dll$between(CallbackInfoReturnable<?> ci) { Loading.between(); }
}
