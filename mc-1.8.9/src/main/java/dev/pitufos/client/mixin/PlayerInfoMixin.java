package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.network.PlayerInfo;
import net.minecraft.resource.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Disguise: the body, the hand, the cape and the head in the tab list all ask here. */
@Mixin(PlayerInfo.class)
abstract class PlayerInfoMixin {
    @Shadow public abstract GameProfile getProfile();

    @ModifyReturnValue(method = "getSkinTexture", at = @At("RETURN"))
    private Identifier pitufos$skin(Identifier real) { return Disguise.skin(getProfile(), real); }

    @ModifyReturnValue(method = "getModelType", at = @At("RETURN"))
    private String pitufos$arms(String real) { return Disguise.model(getProfile(), real); }
}
