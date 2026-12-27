package dev.pitufos.dll.mixin;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.renderer.extract.LevelExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelExtractor.class)
abstract class LevelExtractorMixin {
    @Inject(method = "extract", at = @At("RETURN"))
    private void dll$extracted(CallbackInfo ci) { LevelExtractionEvents.END_EXTRACTION.invoker().endExtraction((LevelExtractor) (Object) this); }
}
