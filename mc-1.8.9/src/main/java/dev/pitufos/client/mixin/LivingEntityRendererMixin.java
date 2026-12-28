package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.pitufos.client.modules.visual.FreeLook;
import dev.pitufos.client.modules.visual.Nametags;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.rotation.Rotations;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.entity.LivingEntityRenderer;
import net.minecraft.client.render.entity.layer.AbstractArmorLayer;
import net.minecraft.client.render.entity.layer.EntityRenderLayer;
import net.minecraft.client.render.platform.GlStateManager;
import net.minecraft.entity.living.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
abstract class LivingEntityRendererMixin {
    private static final String RENDER = "render(Lnet/minecraft/entity/living/LivingEntity;DDDFF)V";
    /** Drawing the outline pass. */
    @Shadow protected boolean renderMarker;
    /** FreeLook turned the camera, not this model. */
    @Unique private boolean pitufos$look;

    @Shadow protected List<EntityRenderLayer<LivingEntity>> layers;

    /** The game outlines the body alone, so the line would run inside of the armor. No "this" in here: another mod may move the call to a static method. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/render/entity/LivingEntityRenderer;renderModel(Lnet/minecraft/entity/living/LivingEntity;FFFFFF)V"))
    private void pitufos$outlineArmor(LivingEntityRenderer<?> self, LivingEntity entity, float progress, float speed, float bob, float yaw, float pitch, float scale, Operation<Void> model) {
        model.call(self, entity, progress, speed, bob, yaw, pitch, scale);
        if (!PlayerESP.glows()) return;
        PlayerESP.outlining = true;
        for (EntityRenderLayer<LivingEntity> layer : ((LivingEntityRendererMixin) (Object) self).layers) if (layer instanceof AbstractArmorLayer) layer.render(entity, progress, speed, 1, bob, yaw, pitch, scale);
        PlayerESP.outlining = false;
    }

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true)
    private void pitufos$start(LivingEntity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        if (renderMarker && PlayerESP.glows() && PlayerESP.glowColor(entity) == 0) ci.cancel();
        else {
            pitufos$look = entity == Minecraft.getInstance().player && FreeLook.restore();
            Rotations.show(entity, partial);
            if (!renderMarker) RenderOptimizer.drawAlone(entity);
        }
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void pitufos$endSilentModel(LivingEntity entity, double x, double y, double z, float yaw, float partial, CallbackInfo ci) {
        Rotations.hide(entity);
        if (pitufos$look) FreeLook.apply();
        pitufos$look = false;
    }

    @Inject(method = "setupSolidState", at = @At("RETURN"))
    private void pitufos$glowColor(LivingEntity entity, CallbackInfoReturnable<Boolean> ci) {
        int color = PlayerESP.glows() ? PlayerESP.glowColor(entity) : 0;
        if (color != 0) GlStateManager.color4f((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, 1);
    }

    @ModifyExpressionValue(method = "renderModel", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/living/LivingEntity;isInvisible()Z"))
    private boolean pitufos$glowInvisible(boolean invisible) { return invisible && !(renderMarker && PlayerESP.glows()); }

    @ModifyReturnValue(method = "shouldRenderNameTag(Lnet/minecraft/entity/living/LivingEntity;)Z", at = @At("RETURN"))
    private boolean pitufos$ownTag(boolean shown, LivingEntity entity) { return entity == Minecraft.getInstance().player ? FakeRole.ownTag() : shown && !Nametags.replaces(entity); }

    @ModifyExpressionValue(method = "renderNameTag(Lnet/minecraft/entity/living/LivingEntity;DDD)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/text/Text;getFormattedString()Ljava/lang/String;"))
    private String pitufos$tag(String name, LivingEntity entity) { return NameProtect.censor(FakeRole.tag(entity, name)); }

    @ModifyExpressionValue(method = "render(Lnet/minecraft/entity/living/LivingEntity;DDDFF)V", at = {@At(value = "FIELD", target = "Lnet/minecraft/entity/living/LivingEntity;walkAnimationSpeed:F"),
        @At(value = "FIELD", target = "Lnet/minecraft/entity/living/LivingEntity;lastWalkAnimationSpeed:F")})
    private float pitufos$noWalk(float speed) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : speed; }

    @ModifyExpressionValue(method = "applyRotation", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/living/LivingEntity;deathTicks:I"))
    private int pitufos$noFall(int ticks) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : ticks; }

    @ModifyReturnValue(method = "getBob", at = @At("RETURN"))
    private float pitufos$noIdle(float age) { return RenderOptimizer.on(m -> m.noAnimation) ? 0 : age; }
}
