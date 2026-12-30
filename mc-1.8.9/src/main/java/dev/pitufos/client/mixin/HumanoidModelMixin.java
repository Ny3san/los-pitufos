package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.CsKnife;
import net.minecraft.client.render.model.entity.HumanoidModel;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** CS Knife: your arm during an inspect, with its sleeve and armor. */
@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Inject(method = "setupAnimation", at = @At("TAIL"))
    private void pitufos$inspect(float limbs, float swing, float age, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) { CsKnife.lift(entity, (HumanoidModel) (Object) this); }
}
