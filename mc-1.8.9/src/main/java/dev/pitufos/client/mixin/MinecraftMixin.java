package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.misc.FastUse;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.visual.Zoom;
import net.minecraft.client.ClientPlayerInteractionManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.living.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MinecraftMixin {
    @Shadow public HitResult crosshairTarget;
    @Unique private boolean pitufos$early;

    /** The keys of this tick are read, its clicks are not handled yet. */
    @Inject(method = "tick", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;hasItemInUse()Z"))
    private void pitufos$preTick(CallbackInfo ci) {
        pitufos$early = true;
        PitufosClient.preTick();
    }

    /** With a screen open or outside a world the game skips its clicks, and with them the hook above. */
    @Inject(method = "tick", at = @At("RETURN"))
    private void pitufos$tick(CallbackInfo ci) {
        if (!pitufos$early) PitufosClient.preTick();
        pitufos$early = false;
        PitufosClient.modules().tick();
    }

    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/living/player/PlayerInventory;scrollInHotbar(I)V"))
    private boolean pitufos$scroll(PlayerInventory inventory, int notches) { return !Zoom.scrolled(notches); }

    /** Fast Use. Only the pause after a vanilla click changes. */
    @ModifyConstant(method = "doUse", constant = @Constant(intValue = 4))
    private int pitufos$fastUse(int ticks) { return FastUse.delay(ticks); }

    @WrapOperation(method = "doUse", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/ClientPlayerInteractionManager;useBlock(Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;Lnet/minecraft/client/world/ClientWorld;Lnet/minecraft/item/ItemStack;Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/util/math/Direction;Lnet/minecraft/util/math/Vec3d;)Z"))
    private boolean pitufos$useBlock(ClientPlayerInteractionManager manager, LocalClientPlayerEntity player, ClientWorld world, ItemStack held, BlockPos pos, Direction side, Vec3d point, Operation<Boolean> click) {
        return !PitufosClient.modules().usesBlock(held, crosshairTarget) && click.call(manager, player, world, held, pos, side, point);
    }
}
