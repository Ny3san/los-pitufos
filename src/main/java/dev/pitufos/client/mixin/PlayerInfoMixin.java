package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.authlib.GameProfile;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Disguise: the tab head, and the base every other skin lookup starts from.
 * The priority makes this run after StreamHider, which puts the account's real skin back at the default 1000.
 */
@Mixin(value = PlayerInfo.class, priority = 2000)
public class PlayerInfoMixin {
    @Shadow @Final private GameProfile profile;

    @ModifyReturnValue(method = "getSkin", at = @At("RETURN"))
    private PlayerSkin pitufos$skin(PlayerSkin skin) {
        return Disguise.skin(0, profile.id(), skin);
    }

    /** FakeRole: the name the server gives your row, for every mod that reads it. */
    @ModifyReturnValue(method = "getTabListDisplayName", at = @At("RETURN"))
    private Component pitufos$role(Component name) {
        if (name == null) return null;
        return FakeRole.me((PlayerInfo) (Object) this) ? FakeRole.own(FakeRole.Place.TAB, name) : FakeRole.of(profile.name(), FakeRole.Place.TAB, name);
    }
}
