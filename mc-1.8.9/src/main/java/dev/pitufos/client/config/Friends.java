package dev.pitufos.client.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.setting.BoolSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;

/** Persisted list of friends, the same in every profile (managed from the Friends drawer). */
public final class Friends {
    public static final int MAX_ALIAS = 16;

    public static final class Friend {
        public final String name;
        /** Shown instead of the name, empty for none. */
        public String alias = "";
        /** Off: this friend counts as any other player, for a duel. The nickname stays. */
        public boolean on = true;

        private Friend(String name) { this.name = name; }
    }

    public static final List<Friend> ALL = new ArrayList<>();
    /** The same switch for all friends at once. */
    public static final BoolSetting USE = new BoolSetting("Use Friends", true);
    /** Returns an error for the drawer or action bar, or null on success. */
    public static String addAndSave(String name) {
        Minecraft mc = Minecraft.getInstance();
        name = name.strip();
        String error = add(name, mc.getSession().getUsername());
        if (error != null) return error;
        return ConfigManager.save() ? null : "Added, but could not save";
    }

    static String add(String name, String self) {
        if (name.isEmpty() || name.length() > 16) return "Enter a name of 1 to 16 characters";
        if (name.equalsIgnoreCase(self)) return "You can't add yourself";
        if (find(name) != null) return "Already in your friends list";
        ALL.add(new Friend(name));
        return null;
    }

    static void remove(String name) { ALL.removeIf(f -> f.name.equalsIgnoreCase(name)); }

    public static boolean removeAndSave(String name) {
        remove(name);
        return ConfigManager.save();
    }

    public static void aliasAndSave(Friend friend, String alias) {
        friend.alias = alias.strip();
        ConfigManager.save();
    }

    /** In the list, also while switched off. */
    public static Friend find(String name) {
        for (int i = 0; i < ALL.size(); i++) if (ALL.get(i).name.equalsIgnoreCase(name)) return ALL.get(i);
        return null;
    }

    /** On the list and switched on. */
    public static boolean has(String name) {
        Friend friend = USE.on() ? find(name) : null;
        return friend != null && friend.on;
    }

    public static boolean has(PlayerEntity player) { return has(player.getGameProfile().getName()); }

    // ---- file

    static JsonArray save() {
        JsonArray list = new JsonArray();
        for (Friend f : ALL) {
            JsonObject o = new JsonObject();
            o.addProperty("name", f.name);
            o.addProperty("alias", f.alias);
            o.addProperty("on", f.on);
            list.add(o);
        }
        return list;
    }

    /** Older versions saved plain names. */
    static void load(JsonArray list, String self) {
        ALL.clear();
        for (JsonElement e : list) {
            JsonObject o = e.isJsonObject() ? e.getAsJsonObject() : null;
            if (add((o == null ? e : o.get("name")).getAsString().strip(), self) != null || o == null) continue;
            Friend friend = ALL.getLast();
            if (o.has("alias")) friend.alias = o.get("alias").getAsString();
            if (o.has("on")) friend.on = o.get("on").getAsBoolean();
        }
    }

    private Friends() {}
}
