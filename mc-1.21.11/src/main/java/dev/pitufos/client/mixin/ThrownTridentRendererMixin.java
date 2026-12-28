package dev.pitufos.client.mixin;

import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Nothing to do in 1.21.11: ItemFeatureRendererMixin covers it. The mixin list is shared with 26.2. */
@Mixin(ThrownTridentRenderer.class)
public class ThrownTridentRendererMixin {}
