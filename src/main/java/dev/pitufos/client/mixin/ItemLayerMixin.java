package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.modules.visual.ItemShader;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Shader "Item Outline"; empty for shields and tridents, which draw a model. */
@Mixin(ItemStackRenderState.LayerRenderState.class)
public class ItemLayerMixin {
    @Shadow @Final private List<BakedQuad> quads;
    @Shadow private FoilType foilType;

    @Inject(method = "submit", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
    private void pitufos$outline(CallbackInfo ci, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) SubmitNodeCollector out) {
        ItemShader.outline(pose, out, quads, foilType != FoilType.NONE);
    }
}
