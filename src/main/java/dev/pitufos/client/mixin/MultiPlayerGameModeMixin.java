package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.modules.DrDonut.SpawnerProtect;
import dev.pitufos.client.modules.DrDonut.SpeedMine;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.pitufos.client.modules.combat.AutoMaceProtect;
import dev.pitufos.client.modules.combat.InstaCart;
import dev.pitufos.client.modules.visual.HitParticles;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
public class MultiPlayerGameModeMixin {
    @Shadow private int destroyDelay;

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"))
    private void pitufos$noBreakDelay(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        var mc = Minecraft.getInstance();
        if (destroyDelay <= 0 || mc.level == null || mc.player == null) return;
        BlockState state = mc.level.getBlockState(pos);
        if (SpeedMine.skipsDelay(state, state.getDestroyProgress(mc.player, mc.level, pos))) destroyDelay = 0;
    }

    @WrapOperation(method = "continueDestroyBlock", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"))
    private float pitufos$speedMine(BlockState state, Player player, BlockGetter level, BlockPos pos, Operation<Float> original) {
        return SpeedMine.progress(state, original.call(state, player, level, pos));
    }

    /** Spawner Protect mines by itself: without the mouse button down vanilla would stop it every tick. */
    @Inject(method = "stopDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void pitufos$keepMining(CallbackInfo ci) { if (SpawnerProtect.mining()) ci.cancel(); }

    @Inject(method = "attack", at = @At("HEAD"))
    private void pitufos$hitParticles(Player player, Entity entity, CallbackInfo ci) {
        Rotations.clicks();
        HitParticles.hit(entity);
    }

    /** Render Optimizer "Crystal Optimize": at the end of attack, so the packet and the local hit are already done. See Marlow's MultiPlayerGameModeMixin. */
    @Inject(method = "attack", at = @At("TAIL"))
    private void pitufos$crystalAttacked(Player player, Entity entity, CallbackInfo ci) {
        if (entity instanceof EndCrystal crystal) RenderOptimizer.crystalAttacked(crystal);
    }

    /** Insta Cart: the bow goes off one tick later, once the server has the rotation of the turned shot. Auto Mace Protect holds its shield. */
    @Inject(method = "releaseUsingItem", at = @At("HEAD"), cancellable = true)
    private void pitufos$keepBowDrawn(Player player, CallbackInfo ci) { if (InstaCart.turning() || AutoMaceProtect.holds()) ci.cancel(); }
}
