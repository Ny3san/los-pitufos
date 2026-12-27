package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.CsKnife;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.modules.visual.ViewModel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.render.ItemInHandRenderer;
import net.minecraft.client.resource.model.ModelTransformations;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Shadow private ItemStack itemInHand;
    @Shadow private float handHeight;
    @Shadow private float lastHandHeight;

    @Inject(method = "renderInFirstPerson", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/platform/GlStateManager;pushMatrix()V", shift = At.Shift.AFTER))
    private void pitufos$viewModel(CallbackInfo ci) { if (itemInHand != null && itemInHand.getItem() != Items.FILLED_MAP) ViewModel.apply(); }

    @Inject(method = "render(Lnet/minecraft/entity/living/LivingEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resource/model/ModelTransformations$Type;)V", at = @At("HEAD"), cancellable = true)
    private void pitufos$knife(LivingEntity entity, ItemStack stack, ModelTransformations.Type type, CallbackInfo ci) {
        if (stack == null) return;
        if (type == ModelTransformations.Type.FIRST_PERSON ? CsKnife.render(stack)
            : type == ModelTransformations.Type.THIRD_PERSON && entity == Minecraft.getInstance().player && CsKnife.renderOnBody(stack)) ci.cancel();
    }

    @Inject(method = "renderOnFireEffect", at = @At("HEAD"), cancellable = true)
    private void pitufos$noFire(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.fire)) ci.cancel(); }

    /** Eating and drinking, and the hand lagging behind when you turn. */
    @Inject(method = {"applyConsuming", "applyHandSway"}, at = @At("HEAD"), cancellable = true)
    private void pitufos$still(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.noAnimation)) ci.cancel(); }

    /** The hand going down for another item. */
    @Inject(method = "tick", at = @At("TAIL"))
    private void pitufos$noEquip(CallbackInfo ci) {
        if (!RenderOptimizer.on(m -> m.noAnimation)) return;
        itemInHand = Minecraft.getInstance().player.inventory.getSelectedItem();
        handHeight = lastHandHeight = 1;
    }
}
