package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.combat.AimAssist;
import dev.pitufos.client.modules.visual.CustomFov;
import dev.pitufos.client.modules.visual.FreeLook;
import dev.pitufos.client.modules.visual.Freecam;
import dev.pitufos.client.modules.visual.Fullbright;
import dev.pitufos.client.modules.visual.NoBlindness;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.modules.visual.Zoom;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.rotation.Rotations;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.entity.particle.ParticleType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class GameRendererMixin {
    private static final String WORLD = "render(IFJ)V", EFFECT = "Lnet/minecraft/entity/living/LivingEntity;hasStatusEffect(Lnet/minecraft/entity/living/effect/StatusEffect;)Z";
    @Shadow @Final private int[] lightMapPixels;

    @Inject(method = "renderWorld", at = @At("HEAD"))
    private void pitufos$frame(CallbackInfo ci) { Zoom.follow(); }

    @Inject(method = WORLD, at = @At("HEAD"))
    private void pitufos$camera(CallbackInfo ci) {
        Freecam.beginFrame();
        FreeLook.apply();
    }

    @Inject(method = WORLD, at = @At("RETURN"))
    private void pitufos$endCamera(CallbackInfo ci) { Freecam.endFrame(); }

    /** Turns the particles towards the camera. */
    @ModifyArg(method = WORLD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setup(Lnet/minecraft/entity/living/player/PlayerEntity;Z)V"))
    private PlayerEntity pitufos$particles(PlayerEntity player) { return Freecam.drawing() ? (PlayerEntity) Minecraft.getInstance().getCamera() : player; }

    /** A spectator sees the caves from inside a block, and so does the free camera. */
    @ModifyExpressionValue(method = WORLD, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;isSpectator()Z"))
    private boolean pitufos$insideBlocks(boolean spectator) { return spectator || Freecam.drawing(); }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void pitufos$noHand(CallbackInfo ci) { if (Freecam.drawing()) ci.cancel(); }

    @ModifyExpressionValue(method = "getFov", at = @At(value = "FIELD", target = "Lnet/minecraft/client/options/GameOptions;fov:F"))
    private float pitufos$fov(float vanilla) { return CustomFov.fov(vanilla); }

    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private float pitufos$zoom(float fov, float partial, boolean world) { return world ? Zoom.fov(fov) : fov; }

    @Inject(method = "updateLightMap", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/texture/DynamicTexture;upload()V"))
    private void pitufos$light(CallbackInfo ci) { Fullbright.light(lightMapPixels); }

    @Inject(method = "pick", at = @At("HEAD"))
    private void pitufos$silentPick(CallbackInfo ci) { Rotations.apply(); }

    @Inject(method = "pick", at = @At("RETURN"))
    private void pitufos$endSilentPick(CallbackInfo ci) { Rotations.restore(); }

    @WrapOperation(method = "render(FJ)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;updateLocalPlayerCamera(FF)V"))
    private void pitufos$turn(LocalClientPlayerEntity player, float dx, float dy, Operation<Void> turn) {
        dx = Zoom.turn(dx);
        dy = Zoom.turn(dy);
        Freecam camera = Freecam.active();
        FreeLook look = FreeLook.active();
        if (camera != null) camera.turn(dx, dy);
        else if (look != null) look.turn(dx, dy);
        else {
            AimAssist.frame(player, dx != 0 || dy != 0, ((MinecraftAccessor) Minecraft.getInstance()).pitufos$timer().partialTick);
            turn.call(player, dx, dy);
        }
    }

    /** The world is drawn, the hand is not. On the text and not on the call, as other mods put their hooks between the two. */
    @Inject(method = "render(IFJ)V", at = @At(value = "CONSTANT", args = "stringValue=hand"))
    private void pitufos$render3d(int pass, float partial, long time, CallbackInfo ci) {
        EspDraw.capture(partial);
        FreeLook.restore();
        PitufosClient.modules().render3d();
    }

    @WrapOperation(method = {"setupClearColor", "setupFog"}, at = @At(value = "INVOKE", target = EFFECT))
    private boolean pitufos$noBlindness(LivingEntity entity, StatusEffect effect, Operation<Boolean> has) { return !(effect == StatusEffect.BLINDNESS && NoBlindness.blindness()) && has.call(entity, effect); }

    @ModifyExpressionValue(method = "setupCamera", at = {@At(value = "FIELD", target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;portalTime:F"),
        @At(value = "FIELD", target = "Lnet/minecraft/client/entity/living/player/LocalClientPlayerEntity;lastPortalTime:F")})
    private float pitufos$noNausea(float time) { return NoBlindness.nausea() ? 0 : time; }

    @Inject(method = "applyHurtCam", at = @At("HEAD"), cancellable = true)
    private void pitufos$noShake(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.hurtCam)) ci.cancel(); }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void pitufos$noWeather(CallbackInfo ci) { if (RenderOptimizer.on(m -> m.removeWeather)) ci.cancel(); }

    /** The splashes on the ground. The rain sound stays. */
    @WrapWithCondition(method = "tickRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/world/ClientWorld;addParticle(Lnet/minecraft/entity/particle/ParticleType;DDDDDD[I)V"))
    private boolean pitufos$noSplash(ClientWorld world, ParticleType type, double x, double y, double z, double dx, double dy, double dz, int[] more) { return !RenderOptimizer.on(m -> m.removeWeather); }
}
