package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.combat.AimAssist;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    @Inject(method = "pick", at = @At("HEAD"))
    private void pitufos$silentPick(CallbackInfo ci) { Rotations.apply(); }

    @Inject(method = "pick", at = @At("RETURN"))
    private void pitufos$endSilentPick(CallbackInfo ci) { Rotations.restore(); }

    @WrapOperation(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;updateLocalPlayerCamera(FF)V"))
    private void pitufos$turn(LocalClientPlayerEntity player, float dx, float dy, Operation<Void> turn, @Local(argsOnly = true) float partial) {
        AimAssist.frame(player, dx != 0 || dy != 0, partial);
        turn.call(player, dx, dy);
    }

    /** The world is drawn, the hand is not. */
    @Inject(method = "render(IFJ)V", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiler/Profiler;swap(Ljava/lang/String;)V", args = "ldc=hand"))
    private void pitufos$render3d(CallbackInfo ci) { PitufosClient.modules().render3d(); }
}
