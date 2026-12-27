package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Screen.class)
abstract class ScreenMixin {
    @WrapWithCondition(method = "renderBackground(I)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/Screen;fillGradient(IIIIII)V"))
    private boolean pitufos$tint(Screen screen, int x1, int y1, int x2, int y2, int top, int bottom) { return !RenderOptimizer.on(m -> m.backgroundTint); }
}
