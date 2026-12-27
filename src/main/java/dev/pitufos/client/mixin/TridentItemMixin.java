package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pitufos.client.modules.DrDonut.TridentUtil;
import dev.pitufos.client.modules.movement.TridentBoost;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.TridentItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Trident Util and Trident Boost. */
@Mixin(TridentItem.class)
public class TridentItemMixin {
    @ModifyExpressionValue(method = {"use", "releaseUsing"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;isInWaterOrRain()Z"))
    private boolean pitufos$dry(boolean wet) { return wet || TridentUtil.dry() || TridentBoost.dry(); }

    @ModifyExpressionValue(method = "releaseUsing", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getTridentSpinAttackStrength(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)F"))
    private float pitufos$boost(float riptide, @Local(argsOnly = true) LivingEntity entity) {
        return entity == Minecraft.getInstance().player ? TridentBoost.strength(riptide) : riptide;
    }

    @ModifyConstant(method = "releaseUsing", constant = @Constant(intValue = 10))
    private int pitufos$charge(int ticks) { return TridentUtil.charge(ticks); }
}
