package dev.pitufos.client;

import dev.pitufos.client.config.ConfigManager;
import dev.pitufos.client.config.Profiles;
import dev.pitufos.client.gui.PitufosV2Screen;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.module.ModuleManager;
import dev.pitufos.client.setting.KeybindSetting;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.lwjgl.input.Keyboard;

public class PitufosClient implements ClientModInitializer {
    public static final String MOD_ID = "pitufosclient", NAME = "Los Pitufos";
    public static final Logger LOGGER = LogManager.getLogger(NAME);
    public static final KeybindSetting OPEN_GUI = new KeybindSetting("Open Menu", Keyboard.KEY_RSHIFT);
    private static ModuleManager modules;
    private static boolean loaded;

    public static ModuleManager modules() { return modules; }

    @Override public void onInitializeClient() { modules = new ModuleManager(); }

    /** The codes of the game: mouse buttons are button - 100. */
    public static void pressed(int code) {
        if (code == 0 || Minecraft.getInstance().screen != null) return; // keys left over from the tick that opened a screen
        load();
        int key = code < 0 ? code + 100 + KeybindSetting.MOUSE : code;
        if (key == OPEN_GUI.get()) {
            Minecraft.getInstance().openScreen(new PitufosV2Screen());
            return;
        }
        boolean changed = false;
        for (Module m : modules.all()) if (m.bind.get() == key) {
            m.toggle();
            changed = true;
        }
        if (changed) ConfigManager.save();
    }

    /** With the first key: the account is not known yet when the mod starts. */
    private static void load() {
        if (loaded) return;
        loaded = true;
        Profiles.init();
    }
}
