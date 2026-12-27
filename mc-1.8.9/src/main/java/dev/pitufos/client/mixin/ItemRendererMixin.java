package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.ItemHighlight;
import net.minecraft.client.render.TextRenderer;
import net.minecraft.client.render.entity.ItemRenderer;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @Inject(method = "renderGuiItemDecorations(Lnet/minecraft/client/render/TextRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V", at = @At("HEAD"))
    private void pitufos$highlight(TextRenderer font, ItemStack stack, int x, int y, String count, CallbackInfo ci) { ItemHighlight.draw(stack, x, y); }
}
