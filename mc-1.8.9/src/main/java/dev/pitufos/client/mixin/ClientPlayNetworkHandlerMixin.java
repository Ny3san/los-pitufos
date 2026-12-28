package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.Connection;
import net.minecraft.network.packet.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPlayNetworkHandler.class)
abstract class ClientPlayNetworkHandlerMixin {
    @Inject(method = "handlePlayerInfo", at = @At("RETURN"))
    private void pitufos$names(CallbackInfo ci) { NameProtect.listed(); }

    @Inject(method = {"handleWorldChunk", "handleCommandSuggestions"}, cancellable = true, at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = "Lnet/minecraft/network/PacketUtils;ensureOnSameThread(Lnet/minecraft/network/packet/Packet;Lnet/minecraft/network/handler/PacketHandler;Lnet/minecraft/util/BlockableEventLoop;)V"))
    private void pitufos$arrives(@Coerce Packet<?> packet, CallbackInfo ci) { if (PitufosClient.modules().arrives(packet)) ci.cancel(); }

    @Inject(method = {"handleWorldChunk", "handleWorldChunks"}, at = @At("RETURN"))
    private void pitufos$applied(@Coerce Packet<?> packet, CallbackInfo ci) { PitufosClient.modules().applied(packet); }

    @WrapOperation(method = "sendPacket", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/packet/Packet;)V"))
    private void pitufos$sends(Connection connection, Packet<?> packet, Operation<Void> send) {
        Packet<?> out = PitufosClient.modules().sends(packet);
        if (out != null) send.call(connection, out);
    }
}
