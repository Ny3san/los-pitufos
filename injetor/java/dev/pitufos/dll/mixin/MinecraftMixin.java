package dev.pitufos.dll.mixin;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "tick", at = @At("HEAD"))
    private void dll$startTick(CallbackInfo ci) { ClientTickEvents.START_CLIENT_TICK.invoker().onStartTick((Minecraft) (Object) this); }

    @Inject(method = "tick", at = @At("RETURN"))
    private void dll$endTick(CallbackInfo ci) { ClientTickEvents.END_CLIENT_TICK.invoker().onEndTick((Minecraft) (Object) this); }

    @Inject(method = "exitWorldAndClose", at = @At("HEAD"))
    private void dll$stopping(CallbackInfo ci) { ClientLifecycleEvents.CLIENT_STOPPING.invoker().onClientStopping((Minecraft) (Object) this); }
}
