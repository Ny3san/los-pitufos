package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.DurabilityNumbers;
import dev.pitufos.client.modules.visual.Performance;
import java.util.List;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemStack.class)
abstract class ItemStackMixin {
    @ModifyReturnValue(method = "getTooltip", at = @At("RETURN"))
    private List<String> pitufos$durability(List<String> lines, PlayerEntity player, boolean advanced) { return DurabilityNumbers.tooltip((ItemStack) (Object) this, lines, advanced); }

    @ModifyReturnValue(method = "hasEnchantmentGlint", at = @At("RETURN"))
    private boolean pitufos$noGlint(boolean shines) { return shines && !Performance.on(m -> m.noGlint); }
}
