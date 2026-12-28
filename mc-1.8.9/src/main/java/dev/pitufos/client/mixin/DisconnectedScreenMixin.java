package dev.pitufos.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.pitufos.client.modules.misc.NameProtect;
import net.minecraft.client.gui.screen.menu.multiplayer.DisconnectedScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Name Protect: the reason may contain your name. */
@Mixin(DisconnectedScreen.class)
abstract class DisconnectedScreenMixin {
    @ModifyExpressionValue(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/text/Text;getFormattedString()Ljava/lang/String;"))
    private String pitufos$censor(String reason) { return NameProtect.censor(reason); }
}
