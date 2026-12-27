package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Name Protect and FakeRole: the floating texts servers use for leaderboards and name tags. */
@Mixin(Display.TextDisplay.class)
abstract class TextDisplayMixin {
    @Shadow private Display.TextDisplay.CachedInfo clientDisplayCache;
    @Unique private int pitufos$names;

    @Inject(method = "cacheDisplay", at = @At("HEAD"))
    private void pitufos$refresh(CallbackInfoReturnable<Display.TextDisplay.CachedInfo> cir) {
        int now = NameProtect.version() + FakeRole.version(); // both only count up
        if (pitufos$names == now) return;
        pitufos$names = now;
        clientDisplayCache = null;
    }

    @ModifyExpressionValue(method = "cacheDisplay", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/Display$TextDisplay$TextRenderState;text()Lnet/minecraft/network/chat/Component;"))
    private Component pitufos$censor(Component text) { return NameProtect.censorChat(FakeRole.show(FakeRole.Place.NAMETAG, text)); }
}
