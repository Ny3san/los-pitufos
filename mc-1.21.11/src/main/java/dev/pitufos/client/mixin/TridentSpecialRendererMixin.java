package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.ItemShader;
import net.minecraft.client.renderer.special.TridentSpecialRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Item Shader "All Items"; the glint itself is in ItemFeatureRendererMixin. */
@Mixin(TridentSpecialRenderer.class)
public class TridentSpecialRendererMixin {
    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true)
    private boolean pitufos$everyItem(boolean foil) { return foil || ItemShader.everyItem(); }
}
