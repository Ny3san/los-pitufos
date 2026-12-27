package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.misc.FastUse;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Fast Use. Only the pause after a vanilla click changes: the modules that hold the use key back set their own. */
@Mixin(Minecraft.class)
abstract class UseDelayMixin {
    @ModifyConstant(method = "startUseItem", constant = @Constant(intValue = 4))
    private int pitufos$fastUse(int ticks) { return FastUse.delay(ticks); }
}
