package dev.pitufos.client.mixin;

import dev.pitufos.client.config.Friends;
import dev.pitufos.client.modules.misc.FakeRole;
import dev.pitufos.client.modules.misc.NameProtect;
import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatGui.class)
abstract class ChatGuiMixin {
    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", at = @At("HEAD"), argsOnly = true)
    private Text pitufos$rename(Text message) {
        FakeRole.heard(message);
        return Disguise.rename(message);
    }

    /** The chat keeps the real message and only lays out the changed one. */
    @ModifyArg(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", index = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/TextRenderUtils;wrapText(Lnet/minecraft/text/Text;ILnet/minecraft/client/render/TextRenderer;ZZ)Ljava/util/List;"))
    private Text pitufos$censor(Text message) { return NameProtect.censorChat(Friends.rename(FakeRole.show(message))); }
}
