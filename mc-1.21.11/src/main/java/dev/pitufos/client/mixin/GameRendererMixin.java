package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.CustomFov;
import dev.pitufos.client.modules.visual.Zoom;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import dev.pitufos.client.modules.visual.Freecam;
import dev.pitufos.client.modules.visual.NoBlindness;
import dev.pitufos.client.modules.visual.RenderOptimizer;
import dev.pitufos.client.render.EspDraw;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Unique private int pitufos$drawnFov;

    // the first Matrix4f.mul in renderLevel applies view bobbing and hurt tilt to the projection
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE",
        target = "Lorg/joml/Matrix4f;mul(Lorg/joml/Matrix4fc;)Lorg/joml/Matrix4f;", ordinal = 0, remap = false))
    private Matrix4fc pitufos$captureBob(Matrix4fc bob) {
        EspDraw.BOB.set(bob);
        return bob;
    }

    /** Render Optimizer "Hurt Cam": no camera tilt on damage or death. Same idea as uku3lig's BetterHurtCam. */
    @Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
    private void pitufos$noHurtCam(CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.hurtCam)) ci.cancel();
    }

    /** Render Optimizer "No Animation": no view bobbing. */
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void pitufos$noViewBob(CallbackInfo ci) {
        if (RenderOptimizer.on(m -> m.noAnimation)) ci.cancel();
    }

    /** Render Optimizer "No Screen Animation" and No Nausea: the only Double read here is the Distortion Effects slider. */
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", remap = false))
    private float pitufos$noWarp(float scale) {
        return RenderOptimizer.on(m -> m.noScreenAnimation) || NoBlindness.nausea() ? 0 : scale;
    }

    /** Freecam: a sleeping player gets no hand and no fire, water or block overlay. */
    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/LivingEntity;isSleeping()Z"))
    private boolean pitufos$noHand(boolean sleeping) { return sleeping || Freecam.active() != null; }

    /** Custom FOV: the projection and the search for visible chunks both start from the option. */
    @ModifyExpressionValue(method = {"getFov", "getProjectionMatrixForCulling"}, at = @At(value = "INVOKE", target = "Ljava/lang/Integer;intValue()I", remap = false))
    private int pitufos$fov(int fov) {
        int now = CustomFov.fov(fov);
        // like the vanilla slider: without it the edges stay empty until the camera moves
        if (now != pitufos$drawnFov) Minecraft.getInstance().levelRenderer.needsUpdate();
        return pitufos$drawnFov = now;
    }

    /** The hand asks without the option, and Zoom leaves it alone. */
    @ModifyReturnValue(method = "getFov", at = @At("RETURN"))
    private float pitufos$zoom(float fov, Camera camera, float partial, boolean option) { return option ? Zoom.fov(fov) : fov; }
}
