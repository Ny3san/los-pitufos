package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.ItemShader;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Item Shader: the layers and the shield and trident models do not know where the item is shown. */
@Mixin(ItemStackRenderState.class)
public class ItemStackRenderStateMixin {
    @Shadow ItemDisplayContext displayContext;

    @Inject(method = "submit", at = @At("HEAD"))
    private void pitufos$context(CallbackInfo ci) { ItemShader.context = displayContext; }
}
