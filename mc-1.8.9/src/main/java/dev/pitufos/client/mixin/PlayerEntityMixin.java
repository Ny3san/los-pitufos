package dev.pitufos.client.mixin;

import dev.pitufos.client.rotation.Rotations;
import net.minecraft.entity.living.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerEntity.class)
abstract class PlayerEntityMixin {
    @Inject(method = {"moveRelative", "jump"}, at = @At("HEAD"))
    private void pitufos$silentWalk(CallbackInfo ci) { Rotations.applyWalking(this); }

    @Inject(method = {"moveRelative", "jump"}, at = @At("RETURN"))
    private void pitufos$endSilentWalk(CallbackInfo ci) { Rotations.restoreWalking(this); }
}
