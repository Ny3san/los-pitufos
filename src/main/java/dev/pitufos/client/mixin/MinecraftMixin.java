package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Inject(method = "pick", at = @At("HEAD"))
    private void pitufos$silentPick(float partial, CallbackInfo ci) { Rotations.apply(); }

    @Inject(method = "pick", at = @At("RETURN"))
    private void pitufos$endSilentPick(float partial, CallbackInfo ci) { Rotations.restore(); }

    /** The game and mods such as Entity Culling keep a glowing entity that is behind walls. Without this they hide the player and the glow with it. */
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void pitufos$glowing(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (PlayerESP.glowColor(entity) != 0) cir.setReturnValue(true);
    }
}
