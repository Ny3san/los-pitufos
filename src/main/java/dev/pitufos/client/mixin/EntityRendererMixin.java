package dev.pitufos.client.mixin;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.Cosmetics;
import dev.pitufos.client.modules.visual.Nametags;
import dev.pitufos.client.modules.visual.PlayerESP;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Player ESP outlines, your own head turned by the modules, and no vanilla name under the panel of Nametags, and the role of FakeRole. */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
    private void pitufos$glow(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        int color = PlayerESP.glowColor(entity);
        if (color != 0) cir.getReturnValue().outlineColor = color;
        var state = cir.getReturnValue();
        if (entity instanceof LocalPlayer own && state instanceof LivingEntityRenderState body) Rotations.show(own, body, partialTick);
        if (entity instanceof LocalPlayer && state instanceof AvatarRenderState avatar) Cosmetics.dress(avatar);
        if (entity instanceof LocalPlayer own) FakeRole.nametag(own, state, partialTick);
        if (state.nameTag != null && Nametags.replaces(entity))
            state.nameTag = null;
        if (state.nameTag != null) state.nameTag = NameProtect.censor(entity instanceof Player other && entity != Minecraft.getInstance().player ? Friends.rename(FakeRole.of(other.getGameProfile().name(), FakeRole.Place.NAMETAG, state.nameTag)) : state.nameTag);
    }

    /** Render Optimizer "No Animation": walking, idle, death, cape, spinning items and crystals. Poses such as sneaking stay. */
    @Inject(method = "createRenderState(Lnet/minecraft/world/entity/Entity;F)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"))
    private void pitufos$freeze(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> cir) {
        if (!RenderOptimizer.on(m -> m.noAnimation)) return;
        cir.getReturnValue().ageInTicks = 0;
        if (cir.getReturnValue() instanceof LivingEntityRenderState living) {
            living.walkAnimationSpeed = 0;
            living.deathTime = 0;
        }
        if (cir.getReturnValue() instanceof AvatarRenderState player)
            player.capeFlap = player.capeLean = player.capeLean2 = 0;
    }
}
