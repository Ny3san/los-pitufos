package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.modules.visual.ItemShader;
import dev.pitufos.client.render.ItemGlint;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.special.TridentSpecialRenderer;
import net.minecraft.client.model.object.projectile.TridentModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TridentSpecialRenderer.class)
public class TridentSpecialRendererMixin {
    @Shadow @Final private TridentModel model;

    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true)
    private boolean pitufos$everyItem(boolean foil) { return foil || ItemShader.everyItem(ItemShader.context); }

    @WrapOperation(method = "submit", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;entityGlint()Lnet/minecraft/client/renderer/rendertype/RenderType;"))
    private RenderType pitufos$accentGlint(Operation<RenderType> vanilla) {
        return ItemShader.customGlint() ? ItemGlint.entityGlint() : vanilla.call();
    }

    @Inject(method = "submit", at = @At("TAIL"))
    private void pitufos$outline(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector out, @Local(argsOnly = true) boolean foil) {
        ItemShader.outline(pose, out, model, foil);
    }
}
