package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.movement.NoJumpDelay;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** The pause after a jump, while the jump key stays down. */
    @ModifyConstant(method = "mobTick", constant = @Constant(intValue = 10))
    private int pitufos$jumpDelay(int ticks) { return (Object) this == Minecraft.getInstance().player ? NoJumpDelay.delay(ticks) : ticks; }
}
