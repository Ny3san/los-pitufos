package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Name Protect: the reason text may contain your name. */
@Mixin(DisconnectedScreen.class)
public class DisconnectedScreenMixin {
    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/network/DisconnectionDetails;reason()Lnet/minecraft/network/chat/Component;"))
    private Component pitufos$censor(Component reason) { return NameProtect.censor(reason); }
}
