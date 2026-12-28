package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.TextSetting;
import net.minecraft.SharedConstants;

/** Sends a saved command or chat message each time its key is pressed. */
public final class CommandMacro extends Module {
    private static final int MACROS = 5;
    private static final int CHAT_LIMIT = 100;

    public CommandMacro() {
        super("Command Macro", "Sends a command or chat message when you press its key.", Category.MISC, "Chat");
        TextSetting previous = null;
        for (int i = 1; i <= MACROS; i++) {
            TextSetting before = previous, command = add(new TextSetting("Command " + i, CHAT_LIMIT));
            command.desc("/command or message");
            KeybindSetting key = add(new KeybindSetting("Key " + i, -1, () -> send(command.get())));
            key.desc("Sends Command " + i + " once per press.");
            if (before != null) {
                command.visibleWhen(() -> !before.get().isBlank() || !command.get().isBlank());
                key.visibleWhen(() -> !before.get().isBlank() || !command.get().isBlank());
            }
            previous = command;
        }
    }

    private void send(String typed) {
        // Servers kick for characters that vanilla's chat box does not accept.
        String text = SharedConstants.stripInvalidChars(typed).strip();
        if (!isEnabled() || text.isEmpty() || mc.player == null) return;
        mc.player.sendChat(text);
    }
}
