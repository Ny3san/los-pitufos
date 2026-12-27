package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.Performance;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import net.minecraft.client.ParticleManager;
import net.minecraft.client.entity.particle.MobAppearanceParticle;
import net.minecraft.client.entity.particle.Particle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Render Optimizer and Performance "Particles": every particle, whatever created it, goes through add. */
@Mixin(ParticleManager.class)
abstract class ParticleManagerMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void pitufos$noParticles(Particle p, CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.particles) || Performance.skipsParticle() || p instanceof MobAppearanceParticle && RenderOptimizer.on(m -> m.noScreenAnimation)) ci.cancel();
    }
}
