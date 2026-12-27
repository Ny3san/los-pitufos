package dev.pitufos.dll.mixin;

import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.multiplayer.prediction.PredictiveAction;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundAttackPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Same places and answers as Fabric API: SUCCESS still tells the server, FAIL stops the click. */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @Shadow @Final private ClientPacketListener connection;
    @Shadow protected abstract void startPrediction(ClientLevel level, PredictiveAction action);

    @Inject(method = "useItemOn", cancellable = true, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;startPrediction(Lnet/minecraft/client/multiplayer/ClientLevel;Lnet/minecraft/client/multiplayer/prediction/PredictiveAction;)V"))
    private void dll$useBlock(LocalPlayer player, InteractionHand hand, BlockHitResult hit, CallbackInfoReturnable<InteractionResult> cir) {
        if (player.isSpectator()) return;
        InteractionResult result = UseBlockCallback.EVENT.invoker().interact(player, player.level(), hand, hit);
        if (result == InteractionResult.PASS) return;
        if (result.consumesAction()) startPrediction((ClientLevel) player.level(), id -> new ServerboundUseItemOnPacket(hand, hit, id));
        cir.setReturnValue(result);
    }

    @Inject(method = "useItem", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;ensureHasSentCarriedItem()V"))
    private void dll$useItem(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        InteractionResult result = UseItemCallback.EVENT.invoker().interact(player, player.level(), hand);
        if (result == InteractionResult.PASS) return;
        if (result == InteractionResult.SUCCESS) {
            startPrediction((ClientLevel) player.level(), id -> new ServerboundUseItemPacket(hand, id, player.getYRot(), player.getXRot()));
        }
        cir.setReturnValue(result);
    }

    @Inject(method = "attack", cancellable = true, at = @At(value = "INVOKE", ordinal = 0,
        target = "Lnet/minecraft/client/multiplayer/ClientPacketListener;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void dll$attack(Player player, Entity entity, CallbackInfo ci) {
        InteractionResult result = AttackEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, entity, null);
        if (result == InteractionResult.PASS) return;
        if (result == InteractionResult.SUCCESS) connection.send(new ServerboundAttackPacket(entity.getId()));
        ci.cancel();
    }
}
