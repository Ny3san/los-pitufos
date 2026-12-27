package dev.pitufos.client.mixin;

import dev.pitufos.client.modules.visual.Disguise;
import net.minecraft.client.gui.chat.ChatGui;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatGui.class)
abstract class ChatGuiMixin {
    @ModifyVariable(method = "addMessage(Lnet/minecraft/text/Text;IIZ)V", at = @At("HEAD"), argsOnly = true)
    private Text pitufos$rename(Text message) { return Disguise.rename(message); }
}
