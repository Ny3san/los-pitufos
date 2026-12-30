package dev.pitufos.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.pitufos.client.modules.visual.Cosmetics;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmetics: the game comes by here for every player it draws, also in the inventory. */
@Mixin(CapeLayer.class)
public class CapeLayerMixin {
    @SuppressWarnings("unchecked")
    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/AvatarRenderState;FF)V", at = @At("HEAD"), cancellable = true)
    private void pitufos$cosmetics(PoseStack pose, SubmitNodeCollector out, int light, AvatarRenderState state, float yRot, float xRot, CallbackInfo ci) {
        if (Cosmetics.render(pose, out, light, state, ((RenderLayer<AvatarRenderState, PlayerModel>) (Object) this).getParentModel())) ci.cancel();
    }
}
