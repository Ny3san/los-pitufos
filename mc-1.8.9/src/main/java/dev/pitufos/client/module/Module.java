package dev.pitufos.client.module;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.Setting;
import java.util.ArrayList;
import java.util.List;

/** One row of the menu. It only holds its state: this version has the menu, not what the modules do. */
public class Module {
    public final String name;
    public final String displayName;
    public final String description;
    public final Category category;
    /** Section title shown in the list (one of {@code ClickGuiScreen.GROUP_ORDER}). */
    public final String group;
    public final KeybindSetting bind = new KeybindSetting("Bind", -1);
    private boolean enabled;
    public final List<Setting<?>> settings = new ArrayList<>();

    Module(String name, String description, Category category, String group) {
        this.name = name;
        this.displayName = name.replaceAll("([a-z])([A-Z])", "$1 $2");
        this.description = description;
        this.category = category;
        this.group = group;
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean on) { enabled = on; }
    public void toggle() { setEnabled(!enabled); }

    /** Name of this module's entry in the config file. */
    public String configKey() { return name; }

    public void save(JsonObject o) {
        o.addProperty("enabled", enabled);
        o.add("bind", bind.save());
        JsonObject s = new JsonObject();
        for (Setting<?> st : settings) {
            var el = st.save();
            if (el != null && !el.isJsonNull()) s.add(st.name, el);
        }
        o.add("settings", s);
    }

    public void load(JsonObject o) {
        bind.load(o.get("bind"));
        if (o.has("settings") && o.get("settings").isJsonObject()) {
            JsonObject s = o.getAsJsonObject("settings");
            for (Setting<?> st : settings) {
                if (!s.has(st.name)) continue;
                try {
                    st.load(s.get(st.name));
                } catch (RuntimeException e) { // one bad value keeps its default, the others still load
                    PitufosClient.LOGGER.error("Could not load {} of {}", st.name, name, e);
                    st.reset();
                }
            }
        }
        if (o.has("enabled")) setEnabled(o.get("enabled").getAsBoolean());
    }

    public void resetSettings() { for (Setting<?> s : settings) s.reset(); }
}
