package dev.pitufos.dll.mixin;

import net.minecraft.client.gui.font.FontSet;
import dev.pitufos.dll.Loading;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A slow part of the reload, see {@link Loading#between}. */
@Mixin(FontSet.class)
public class FontSetMixin {
    @Inject(method = "reload", at = @At("HEAD"))
    private void dll$between(CallbackInfo ci) { Loading.between(); }
}
