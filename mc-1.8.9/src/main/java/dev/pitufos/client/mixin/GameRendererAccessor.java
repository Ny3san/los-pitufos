package dev.pitufos.client.mixin;

import net.minecraft.client.render.GameRenderer;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GameRenderer.class)
public interface GameRendererAccessor {
    @Invoker("loadShader") void pitufos$loadShader(Identifier shader);
}
