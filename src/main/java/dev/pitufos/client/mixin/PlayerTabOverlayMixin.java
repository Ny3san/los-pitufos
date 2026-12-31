package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import net.minecraft.client.multiplayer.PlayerInfo;
import java.util.List;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Disguise, FakeRole and Name Protect: the names in the tab list, above it and below it. */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {
    @ModifyReturnValue(method = "getPlayerInfos", at = @At("RETURN"))
    private List<PlayerInfo> pitufos$groupRank(List<PlayerInfo> players) {
        return FakeRole.groupTab(players);
    }

    @ModifyReturnValue(method = "getNameForDisplay", at = @At("RETURN"))
    private Component pitufos$rename(Component name, PlayerInfo info) {
        if (FakeRole.me(info)) {
            name = FakeStats.tab(name);
            if (info.getTabListDisplayName() == null) name = FakeRole.own(FakeRole.Place.TAB, name); // else PlayerInfoMixin did
        } else if (info.getTabListDisplayName() == null) name = FakeRole.of(info.getProfile().name(), FakeRole.Place.TAB, name);
        return NameProtect.censor(Disguise.rename(Friends.rename(name)));
    }

    @ModifyExpressionValue(method = "extractRenderState", at = {
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;header:Lnet/minecraft/network/chat/Component;"),
        @At(value = "FIELD", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;footer:Lnet/minecraft/network/chat/Component;")})
    private Component pitufos$censorEdges(Component text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.TAB, FakeStats.tab(text))); }
}
