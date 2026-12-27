package dev.pitufos.client.mixin;

import dev.pitufos.client.PitufosClient;
import net.minecraft.client.options.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyBinding.class)
public class KeyBindingMixin {
    /** Every key or mouse button that goes down while no screen is open. */
    @Inject(method = "click", at = @At("HEAD"))
    private static void pitufos$click(int key, CallbackInfo ci) { PitufosClient.pressed(key); }
}
