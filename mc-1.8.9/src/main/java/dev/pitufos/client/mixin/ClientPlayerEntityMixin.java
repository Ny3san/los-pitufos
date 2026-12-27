package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.entity.living.player.ClientPlayerEntity;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Runs after Better Cloaks, which puts its own cape in the same place: the cape chosen in Disguise wins. */
@Mixin(value = ClientPlayerEntity.class, priority = 1100)
abstract class ClientPlayerEntityMixin {
    @ModifyReturnValue(method = "getCapeTextureLocation", at = @At("RETURN"))
    private Identifier pitufos$cape(Identifier real) { return Disguise.cape(((ClientPlayerEntity) (Object) this).getGameProfile(), real); }
}
