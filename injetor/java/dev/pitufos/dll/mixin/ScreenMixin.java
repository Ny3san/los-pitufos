package dev.pitufos.dll.mixin;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Screen.class)
abstract class ScreenMixin {
    @Inject(method = "init(II)V", at = @At("HEAD"))
    private void dll$beforeInit(CallbackInfo ci) { ScreenEvents.reset((Screen) (Object) this); }

    @Inject(method = "init(II)V", at = @At("RETURN"))
    private void dll$afterInit(int width, int height, CallbackInfo ci) {
        ScreenEvents.AFTER_INIT.invoker().afterInit(Minecraft.getInstance(), (Screen) (Object) this, width, height);
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
    private void dll$extracted(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        ScreenEvents.fireExtract((Screen) (Object) this, graphics, mouseX, mouseY, delta);
    }
}
