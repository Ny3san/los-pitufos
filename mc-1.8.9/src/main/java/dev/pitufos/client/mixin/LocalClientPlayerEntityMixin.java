package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.DrDonut.AirStuck;
import dev.pitufos.client.modules.movement.ToggleSprint;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalClientPlayerEntity.class)
abstract class LocalClientPlayerEntityMixin {
    @Inject(method = "mobTick", at = @At("HEAD"), cancellable = true)
    private void pitufos$airStuck(CallbackInfo ci) { if (AirStuck.active()) ci.cancel(); }

    @Inject(method = "sendMovementToServer", at = @At("HEAD"))
    private void pitufos$silentMovement(CallbackInfo ci) { Rotations.apply(); }

    @Inject(method = "sendMovementToServer", at = @At("RETURN"))
    private void pitufos$endSilentMovement(CallbackInfo ci) { Rotations.restore(); }

    @ModifyExpressionValue(method = "mobTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/options/KeyBinding;isPressed()Z"))
    private boolean pitufos$sprintKey(boolean down) { return ToggleSprint.held(down); }
}
