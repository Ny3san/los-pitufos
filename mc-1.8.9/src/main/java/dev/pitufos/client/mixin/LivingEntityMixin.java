package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.movement.NoJumpDelay;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.modules.visual.ViewModel;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    /** Only read for drawing. */
    @ModifyReturnValue(method = "getAttackAnimationProgress", at = @At("RETURN"))
    private float pitufos$noSwing(float progress) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : progress; }

    @ModifyReturnValue(method = "getArmSwingDuration", at = @At("RETURN"))
    private int pitufos$swingSpeed(int ticks) { return (Object) this == Minecraft.getInstance().player ? ViewModel.swingTicks(ticks) : ticks; }

    /** The pause after a jump, while the jump key stays down. */
    @ModifyConstant(method = "mobTick", constant = @Constant(intValue = 10))
    private int pitufos$jumpDelay(int ticks) { return (Object) this == Minecraft.getInstance().player ? NoJumpDelay.delay(ticks) : ticks; }
}
