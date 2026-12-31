package dev.pitufos.dll.mixin;

import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
abstract class ClientPacketListenerMixin {
    @Inject(method = "handleLogin", at = @At("RETURN"))
    private void dll$login(CallbackInfo ci) { ClientCommands.rebuild((ClientPacketListener) (Object) this); }

    @Inject(method = "handleCommands", at = @At("RETURN"))
    private void dll$tree(CallbackInfo ci) { ClientCommands.addTo((ClientPacketListener) (Object) this); }

    @Inject(method = {"sendCommand", "sendUnattendedCommand"}, at = @At("HEAD"), cancellable = true)
    private void dll$send(String command, CallbackInfo ci) {
        if (ClientCommands.execute((ClientPacketListener) (Object) this, command)) ci.cancel();
    }
}
