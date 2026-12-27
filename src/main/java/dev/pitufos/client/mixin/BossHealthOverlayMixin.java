package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Name Protect and FakeRole: a boss bar can hold a name. */
@Mixin(BossHealthOverlay.class)
public class BossHealthOverlayMixin {
    @ModifyExpressionValue(method = "extractRenderState", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/gui/components/LerpingBossEvent;getName()Lnet/minecraft/network/chat/Component;"))
    private Component pitufos$censor(Component name) { return NameProtect.censor(FakeRole.show(FakeRole.Place.OTHER, name)); }
}
