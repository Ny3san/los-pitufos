package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.DrDonut.FakeStats;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.Disguise;
import java.util.List;
import net.minecraft.client.gui.overlay.PlayerTabOverlay;
import net.minecraft.client.network.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Disguise, FakeRole and Name Protect: the names in the tab list, above it and below it. */
@Mixin(PlayerTabOverlay.class)
abstract class PlayerTabOverlayMixin {
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", remap = false, target = "Lcom/google/common/collect/Ordering;sortedCopy(Ljava/lang/Iterable;)Ljava/util/List;"))
    private List<PlayerInfo> pitufos$groupRank(List<PlayerInfo> players) { return FakeRole.groupTab(players); }

    @ModifyReturnValue(method = "getDisplayName", at = @At("RETURN"))
    private String pitufos$rename(String name, PlayerInfo info) {
        return NameProtect.censor(Disguise.rename(Friends.rename(FakeRole.me(info) ? FakeRole.own(FakeRole.Place.TAB, FakeStats.tab(name)) : FakeRole.of(info.getProfile().getName(), FakeRole.Place.TAB, name))));
    }

    /** The header and the footer. */
    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/text/Text;getFormattedString()Ljava/lang/String;"))
    private String pitufos$censorEdges(String text) { return NameProtect.censor(FakeRole.show(FakeRole.Place.TAB, FakeStats.tab(text))); }
}
