package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.combat.KeyTaps;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.Input;
import net.minecraft.client.entity.living.player.KeyboardInput;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardInput.class)
abstract class KeyboardInputMixin extends Input {
    @Inject(method = "tick", at = @At("RETURN"))
    private void pitufos$keys(CallbackInfo ci) {
        LocalClientPlayerEntity p = Minecraft.getInstance().player;
        if (p == null || p.input != this) return;
        KeyTaps.apply(this);
        Rotations.walkKeys(p, this);
    }
}
