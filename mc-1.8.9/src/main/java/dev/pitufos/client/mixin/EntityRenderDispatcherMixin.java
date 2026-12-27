package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.Performance;
import net.minecraft.client.render.Culler;
import net.minecraft.client.render.entity.EntityRenderDispatcher;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityRenderDispatcher.class)
abstract class EntityRenderDispatcherMixin {
    @ModifyReturnValue(method = "shouldRender", at = @At("RETURN"))
    private boolean pitufos$near(boolean shown, Entity entity, Culler view, double x, double y, double z) { return shown && !Performance.tooFar(entity, x, y, z); }
}
