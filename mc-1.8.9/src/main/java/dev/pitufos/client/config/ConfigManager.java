package dev.pitufos.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.Setting;
import dev.pitufos.client.setting.TextSetting;
import java.util.Set;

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

    /** What never goes from one player to another: who you pretend to be, and a key that deletes things. */
    private static final Set<String> OWN = Set.of("Disguise", "FakeRole", "Self Destruct");

    /** A config without the texts in it (webhooks, names, commands, links): only values that this version knows are left. */
    static JsonObject clean(JsonObject root) {
        JsonObject mods = root.get("modules") instanceof JsonObject o ? o : new JsonObject(), cleanMods = new JsonObject(), out = new JsonObject();
        for (Module m : PitufosClient.modules().all()) {
            if (OWN.contains(m.name) || !(mods.get(m.configKey()) instanceof JsonObject from)) continue;
            JsonObject one = new JsonObject();
            for (String key : new String[] {"enabled", "bind"}) if (from.has(key) && from.get(key).isJsonPrimitive()) one.add(key, from.get(key));
            one.add("settings", values(from.get("settings"), m.settings));
            cleanMods.add(m.configKey(), one);
        }
        out.add("modules", cleanMods);
        out.add("gui", values(root.get("gui"), GuiSettings.ALL));
        return out;
    }

    private static JsonObject values(JsonElement from, Iterable<? extends Setting<?>> known) {
        JsonObject out = new JsonObject();
        if (from instanceof JsonObject o) for (Setting<?> s : known) if (!(s instanceof TextSetting) && o.has(s.name)) out.add(s.name, o.get(s.name));
        return out;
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
