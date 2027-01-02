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

    /** Ticks until a save asked for by {@link #saveSoon}; 0 = none. */
    private static int saveIn;
    /** Set by Self Destruct: nothing writes to disk again, so the wiped files stay gone. */
    private static boolean wiped;

    /** Keeps the live settings, see {@link Profiles#write}. */
    public static boolean save() {
        saveIn = 0;
        return !wiped && Profiles.write(live());
    }

    /** After a wipe: block every further save until the game is restarted. */
    static void stopSaving() { wiped = true; saveIn = 0; }

    /** Saves two seconds later: a key pressed in a fight must not wait for the disk. */
    public static void saveSoon() { if (saveIn == 0) saveIn = 40; }

    public static void tick() { if (saveIn > 0 && --saveIn == 0) save(); }

    /** Makes a profile live. Whatever it does not mention, or holds broken, goes back to its default. */
    static void apply(JsonObject root) {
        JsonObject mods = root.get("modules") instanceof JsonObject o ? o : new JsonObject();
        try {
            mergeFinders(mods);
        } catch (RuntimeException e) {
            PitufosClient.LOGGER.error("Could not convert the old finder settings", e);
        }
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

    // The old Base Finder used a numeric sensitivity, Chunk Finder used a confidence band.
    private static void mergeFinders(JsonObject mods) {
        JsonObject base = mods.getAsJsonObject("Base Finder");
        JsonObject chunk = mods.getAsJsonObject("Chunk Finder");
        JsonObject old = base == null ? null : base.getAsJsonObject("settings");
        if (chunk == null && (old == null || !old.has("Method"))) return;
        boolean baseOn = base != null && base.has("enabled") && base.get("enabled").getAsBoolean();
        boolean chunkOn = chunk != null && chunk.has("enabled") && chunk.get("enabled").getAsBoolean();
        boolean useBase = chunk == null || (baseOn && !chunkOn);
        JsonObject primary = useBase ? base : chunk;
        JsonObject secondary = useBase ? chunk : base;
        if ((!primary.has("bind") || primary.get("bind").getAsInt() < 0) && secondary != null && secondary.has("bind"))
            primary.add("bind", secondary.get("bind"));
        JsonObject settings = chunk != null && chunk.has("settings") ? chunk.getAsJsonObject("settings") : new JsonObject();
        if (old != null) {
            for (var e : old.entrySet()) {
                if (e.getKey().endsWith(" Color")) settings.add(e.getKey(), e.getValue());
            }
            if (useBase) {
                for (String key : new String[]{"Through Walls", "Tracers", "Discovery panel"})
                    if (old.has(key)) settings.add(key, old.get(key));
                if (old.has("Simulation distance")) settings.add("Simulation Distance", old.get("Simulation distance"));
                if (old.has("Object / inspect range")) settings.add("Range", old.get("Object / inspect range"));
                if (old.has("Look-to-inspect panel")) settings.add("Look-to-inspect", old.get("Look-to-inspect panel"));
                if (old.has("Sensitivity")) settings.add("Min Score", old.get("Sensitivity"));
                settings.addProperty("Sensitivity", "All");
                settings.addProperty("Render", true);
                settings.addProperty("Block Markers", true);
                settings.addProperty("Alerts", "Off");
                settings.remove("Fill Opacity");
            }
        }
        if (!useBase && settings.has("Min Score") && settings.get("Min Score").getAsInt() == 0)
            settings.addProperty("Min Score", 2);
        if (baseOn && chunkOn) {
            settings.addProperty("Render", true);
            settings.addProperty("Block Markers", true);
        }
        if (!useBase) settings.addProperty("Discovery panel", baseOn && old != null && old.has("Discovery panel")
                && old.get("Discovery panel").getAsBoolean());
        primary.add("settings", settings);
        mods.add("Base Finder", primary);
        mods.remove("Chunk Finder");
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
