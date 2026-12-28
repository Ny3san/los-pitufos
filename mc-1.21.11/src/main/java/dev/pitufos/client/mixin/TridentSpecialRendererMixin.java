package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.modules.visual.ItemShader;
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

/** Item Shader "All Items"; the glint itself is in ItemFeatureRendererMixin. */
@Mixin(TridentSpecialRenderer.class)
public class TridentSpecialRendererMixin {
    @Shadow @Final private TridentModel model;

    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true)
    private boolean pitufos$everyItem(boolean foil) { return foil || ItemShader.everyItem(ItemShader.context); }

    /** Before the model's own flip is taken back. */
    @Inject(method = "submit", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void pitufos$outline(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector out, @Local(argsOnly = true) boolean foil) {
        ItemShader.outline(pose, out, model, foil);
    }
}
