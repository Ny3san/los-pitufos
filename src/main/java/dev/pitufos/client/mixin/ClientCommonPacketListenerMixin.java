package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lets the modules change or drop what the game sends. */
@Mixin(ClientCommonPacketListenerImpl.class)
public class ClientCommonPacketListenerMixin {
    @WrapOperation(method = "send", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void pitufos$send(Connection connection, Packet<?> packet, Operation<Void> original) {
        Packet<?> out = Minecraft.getInstance().isSameThread() ? PitufosClient.modules().sends(packet) : packet;
        if (out != null) original.call(connection, out);
    }
}
