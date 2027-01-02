package dev.pitufos.client.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.text.Censor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.text.Text;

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
    /** The names friends chose in Disguise, by the real ones. A nickname goes first. */
    private static Map<String, String> disguised = Map.of();
    /** Every name that has a nickname; null when none has. */
    private static Pattern aliases;

    /** Returns an error for the drawer or action bar, or null on success. */
    public static String addAndSave(String name) {
        Minecraft mc = Minecraft.getInstance();
        name = name.strip();
        String error = add(name, mc.getSession().getUsername());
        if (error != null) return error;
        changed();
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
        changed();
        return ConfigManager.save();
    }

    public static void aliasAndSave(Friend friend, String alias) {
        friend.alias = alias.strip();
        changed();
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

    // ---- nicknames

    /** Puts nicknames over the names in a line, only for drawing. */
    public static String rename(String line) {
        return aliases == null || line == null ? line : aliases.matcher(line).replaceAll(m -> Matcher.quoteReplacement(shown(m)));
    }

    /** A chat line: keeps colours and click events. */
    public static Text rename(Text line) {
        return aliases == null || !aliases.matcher(line.getString()).find() ? line : Censor.replace(line, aliases, Friends::shown, style -> style);
    }

    private static String shown(MatchResult match) { return shown(find(match.group().replaceAll("\u00A7.", ""))); }

    private static String shown(Friend f) { return f.alias.isEmpty() ? disguised.getOrDefault(f.name.toLowerCase(Locale.ROOT), "") : f.alias; }

    public static void disguised(Map<String, String> names) {
        Map<String, String> now = new HashMap<>();
        names.forEach((name, alias) -> now.put(name.toLowerCase(Locale.ROOT), alias));
        if (now.equals(disguised)) return;
        disguised = now;
        changed();
    }

    private static void compile() {
        String names = ALL.stream().filter(f -> !shown(f).isEmpty())
            .map(f -> "(?:(?<=\u00A7.)|(?<![\\w.,:/-]))" + String.join("(?:\u00A7.)*", f.name.split("")) + "(?!\\w)").collect(Collectors.joining("|"));
        aliases = names.isEmpty() ? null : Pattern.compile(names, Pattern.CASE_INSENSITIVE);
    }

    /** The chat history is laid out once, so it is laid out again. */
    private static void changed() {
        compile();
        Minecraft mc = Minecraft.getInstance();
        if (mc.world != null) mc.gui.getChat().reset();
    }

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
        compile();
    }

    private Friends() {}
}
