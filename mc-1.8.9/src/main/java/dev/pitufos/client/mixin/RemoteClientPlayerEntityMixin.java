package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.combat.Track;
import net.minecraft.client.entity.living.player.RemoteClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Position packets of other players, for {@link Track}. */
@Mixin(RemoteClientPlayerEntity.class)
abstract class RemoteClientPlayerEntityMixin {
    @Inject(method = "lerpPositionAndAngles", at = @At("HEAD"))
    private void pitufos$track(double x, double y, double z, float yaw, float pitch, int steps, boolean teleport, CallbackInfo ci) {
        Track.packet((PlayerEntity) (Object) this, new Vec3d(x, y, z));
    }
}
