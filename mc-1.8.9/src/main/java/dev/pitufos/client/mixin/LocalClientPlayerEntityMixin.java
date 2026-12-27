package dev.pitufos.client.mixin;

import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalClientPlayerEntity.class)
abstract class LocalClientPlayerEntityMixin {
    @Inject(method = "sendMovementToServer", at = @At("HEAD"))
    private void pitufos$silentMovement(CallbackInfo ci) { Rotations.apply(); }

    @Inject(method = "sendMovementToServer", at = @At("RETURN"))
    private void pitufos$endSilentMovement(CallbackInfo ci) { Rotations.restore(); }
}
