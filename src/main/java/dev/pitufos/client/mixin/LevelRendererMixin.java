package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.PlayerESP;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Player ESP "Aura": our own post effect instead of vanilla's for the outlines of glowing entities. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererMixin {
    @Unique private static final Identifier PITUFOS_AURA = Identifier.fromNamespaceAndPath("pitufosclient", "player_aura");

    @ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ShaderManager;getPostChain(Lnet/minecraft/resources/Identifier;Ljava/util/Set;)Lnet/minecraft/client/renderer/PostChain;"), index = 0)
    private Identifier pitufos$aura(Identifier chain) { return PlayerESP.aura() ? PITUFOS_AURA : chain; }
}
