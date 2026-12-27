package dev.pitufos.client.mixin;

import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/entity/living/LivingEntity;DDDFF)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void pitufos$silentModel(LivingEntity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) { Rotations.show(entity, partial); }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void pitufos$endSilentModel(LivingEntity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) { Rotations.hide(entity); }
}
