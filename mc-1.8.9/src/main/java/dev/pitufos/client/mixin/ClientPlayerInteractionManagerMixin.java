package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.DrDonut.SpeedMine;
import net.minecraft.block.Block;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerInteractionManager.class)
abstract class ClientPlayerInteractionManagerMixin {
    @Shadow private int miningCooldown;

    @WrapOperation(method = {"startMiningBlock", "tickBlockMining"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/block/Block;getMiningSpeed(Lnet/minecraft/entity/living/player/PlayerEntity;Lnet/minecraft/world/World;Lnet/minecraft/util/math/BlockPos;)F"))
    private float pitufos$speedMine(Block block, PlayerEntity player, World world, BlockPos pos, Operation<Float> speed) {
        return SpeedMine.progress(block, speed.call(block, player, world, pos));
    }

    @Inject(method = "tickBlockMining", at = @At("HEAD"))
    private void pitufos$noBreakDelay(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> ci) {
        if (miningCooldown <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        Block block = mc.world.getBlockState(pos).getBlock();
        if (SpeedMine.skipsDelay(block, block.getMiningSpeed(mc.player, mc.world, pos))) miningCooldown = 0;
    }

    @Inject(method = "attackEntity", at = @At("HEAD"))
    private void pitufos$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
        if (player == Minecraft.getInstance().player) PitufosClient.modules().attacks(target);
    }
}
