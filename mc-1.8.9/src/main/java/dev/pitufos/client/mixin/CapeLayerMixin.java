package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.Cosmetics;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerRenderer;
import net.minecraft.client.render.entity.layer.CapeLayer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmetics: the game comes by here for every player it draws, also in the inventory. */
@Mixin(CapeLayer.class)
abstract class CapeLayerMixin {
    @Shadow @Final private PlayerRenderer parent;

    @Inject(method = "render(Lnet/minecraft/client/entity/living/player/ClientPlayerEntity;FFFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void pitufos$cosmetics(ClientPlayerEntity player, float walk, float speed, float partial, float age, float yaw, float pitch, float scale, CallbackInfo ci) {
        if (Cosmetics.render(player, parent.getModel(), partial)) ci.cancel();
    }
}
