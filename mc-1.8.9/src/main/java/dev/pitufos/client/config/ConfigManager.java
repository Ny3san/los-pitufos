package dev.pitufos.client.config;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.Setting;

public final class ConfigManager {
    /** The live settings, as a profile file holds them. */
    static JsonObject live() {
        JsonObject root = new JsonObject();
        JsonObject mods = new JsonObject();
        for (Module m : PitufosClient.modules().all()) {
            JsonObject o = new JsonObject();
            m.save(o);
            mods.add(m.configKey(), o);
        }
        root.add("modules", mods);
        JsonObject gui = new JsonObject();
        for (Setting<?> s : GuiSettings.ALL) gui.add(s.name, s.save());
        root.add("gui", gui);
        return root;
    }

    /** Keeps the live settings, see {@link Profiles#write}. */
    public static boolean save() {
        return Profiles.write(live());
    }

    /** Makes a profile live. Whatever it does not mention, or holds broken, goes back to its default. */
    static void apply(JsonObject root) {
        JsonObject mods = root.get("modules") instanceof JsonObject o ? o : new JsonObject();
        for (Module m : PitufosClient.modules().all()) {
            m.resetSettings();
            m.bind.reset();
            JsonObject o = mods.get(m.configKey()) instanceof JsonObject saved ? saved : new JsonObject();
            try {
                m.load(o);
            } catch (RuntimeException e) {
                PitufosClient.LOGGER.error("Could not load the settings of {}", m.name, e);
                m.setEnabled(false);
            }
            if (!o.has("enabled")) m.setEnabled(false);
        }
        JsonObject gui = root.get("gui") instanceof JsonObject o ? o : new JsonObject();
        for (Setting<?> s : GuiSettings.ALL) {
            s.reset();
            try {
                s.load(gui.get(s.name));
            } catch (RuntimeException e) {
                PitufosClient.LOGGER.error("Could not load {}", s.name, e);
            }
        }
    }

    /** The live settings only. Friends are not part of a profile. */
    public static void resetAll() {
        for (Module m : PitufosClient.modules().all()) {
            m.resetSettings();
            m.bind.reset();
            m.setEnabled(false);
        }
        for (Setting<?> s : GuiSettings.ALL) s.reset();
    }

    private ConfigManager() {}
}
