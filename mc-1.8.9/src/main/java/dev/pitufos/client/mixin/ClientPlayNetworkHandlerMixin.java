package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "handlePlayerInfo", at = @At("RETURN"))
    private void pitufos$names(CallbackInfo ci) { NameProtect.listed(); }
}
