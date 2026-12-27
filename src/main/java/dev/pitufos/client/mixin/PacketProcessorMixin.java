package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Shows the modules every packet of the server, on the game thread. */
@Mixin(targets = "net.minecraft.network.PacketProcessor$ListenerAndPacket")
public class PacketProcessorMixin {
    @WrapOperation(method = "handle", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/Packet;handle(Lnet/minecraft/network/PacketListener;)V"))
    private void pitufos$handle(Packet<?> packet, PacketListener listener, Operation<Void> original) {
        // a single-player server handles its packets here too
        if (!(listener instanceof ClientPacketListener)) original.call(packet, listener);
        else if (!PitufosClient.modules().receives(packet)) {
            original.call(packet, listener);
            PitufosClient.modules().received(packet);
        }
    }
}
