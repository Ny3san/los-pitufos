package dev.pitufos.client.config;

import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import java.io.IOException;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Named configurations, one file each. A file dropped into the folder shows up as a profile. */
public final class Profiles {
    public static final String DEFAULT = "Default";
    /** Shared configs are kept apart by it: 1.8.9 has other modules. */
    static final String GAME = "1.8.9";
    // Windows reserves the device names, with any extension
    private static final Pattern NAME = Pattern.compile("(?i)(?!(?:con|prn|aux|nul|com\\d|lpt\\d)(?:\\.|$))[a-z0-9][a-z0-9 _.-]{0,31}");

    private static final TreeSet<String> ALL = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private static String active = DEFAULT;
    private static boolean manual;
    /** The profile whose unsaved changes {@link #live} holds, or empty. */
    private static String liveOf = "";
    private static Path file(String name) { return JsonFiles.dir().resolve("profiles").resolve(name + ".json"); }
    /** The live settings while another profile than Default is active: its own file changes only when it is saved. */
    private static Path live() { return JsonFiles.dir().resolve("live.json"); }
    private static Path index() { return JsonFiles.dir().resolve("profiles.json"); }

    public static String active() { return active; }
    public static Collection<String> names() { return ALL; }
    // ---- files

    /** The id of the linked Discord account, null without one. */
    public static String discord() { return Account.id(); }

    /** Its name, empty if it is not known. */
    public static String discordName() { return Account.name(); }

    private static String account() { return Minecraft.getInstance().getSession().getUsername(); }

    public static void init() {
        if (!Account.linked()) Account.start(JsonFiles.local());
        JsonObject index = JsonFiles.read(index());
        String start = DEFAULT;
        if (index != null) {
            try {
                if (index.has("friends")) Friends.load(index.getAsJsonArray("friends"), account());
                Friends.USE.load(index.get("useFriends"));
                PitufosClient.OPEN_GUI.load(index.get("menuKey"));
                GuiSettings.LANGUAGE.load(index.get("language"));
                GuiSettings.V2.load(index.get("menuV2"));
                if (index.has("active")) start = index.get("active").getAsString();
            } catch (RuntimeException e) {
                PitufosClient.LOGGER.error("Some of {} was ignored", index(), e);
            }
        }
        refresh();
        if (index == null && !Files.exists(file(DEFAULT))) {
            ConfigManager.save();
            return;
        }
        active = ALL.contains(start) ? find(start) : DEFAULT;
        manual = !active.equalsIgnoreCase(DEFAULT);
        // indexes of older versions do not name it; there it was the chosen one
        liveOf = index != null && index.has("live") ? index.get("live").getAsString() : manual ? active : "";
        read(true);
    }

    /** Matches the list with the files on disk. */
    public static void refresh() {
        try {
            Files.createDirectories(file(DEFAULT).getParent());
            try (var files = Files.newDirectoryStream(file(DEFAULT).getParent(), "*.json")) {
                for (Path f : files) {
                    String name = f.getFileName().toString();
                    ALL.add(name.substring(0, name.length() - ".json".length()));
                }
            }
            ALL.removeIf(name -> !Files.exists(file(name)));
        } catch (IOException e) {
            PitufosClient.LOGGER.error("Could not list profiles", e);
        }
        ALL.add(DEFAULT);
    }

    /** Keeps the live settings for the next start, and writes the index. Only Default takes them over by itself. */
    static boolean write(JsonObject live) {
        boolean named = !active.equalsIgnoreCase(DEFAULT);
        boolean saved = named ? JsonFiles.write(live(), live) : store(active, live);
        if (named && saved) liveOf = active;
        return writeIndex() && saved;
    }

    private static boolean writeIndex() {
        if (manual && active.equalsIgnoreCase(DEFAULT)) liveOf = ""; // loading another profile by hand drops the changes
        JsonObject index = new JsonObject();
        index.addProperty("live", liveOf);
        // an automatic choice belongs to the server it was made for
        index.addProperty("active", manual ? active : DEFAULT);
        index.add("friends", Friends.save());
        index.add("useFriends", Friends.USE.save());
        index.add("language", GuiSettings.LANGUAGE.save());
        index.add("menuV2", GuiSettings.V2.save());
        index.add("menuKey", PitufosClient.OPEN_GUI.save());
        return JsonFiles.write(index(), index);
    }

    /** Makes the active profile live, with its unsaved changes if there are any and they are wanted. */
    private static void read(boolean unsaved) {
        JsonObject root = unsaved && active.equals(liveOf) ? JsonFiles.read(live()) : null;
        if (root == null) root = JsonFiles.read(file(active));
        ConfigManager.apply(root == null ? new JsonObject() : root);
    }

    // ---- actions; each returns false when it cannot be done

    /** Themes autosave independently of unsaved module edits in a named profile. */
    public static boolean saveTheme() {
        if (!ConfigManager.save()) return false;
        if (active.equalsIgnoreCase(DEFAULT)) return true;
        JsonObject snapshot = JsonFiles.read(file(active));
        if (snapshot == null) return false;
        JsonObject gui = snapshot.get("gui") instanceof JsonObject existing ? existing : new JsonObject();
        for (var setting : List.of(GuiSettings.THEME, GuiSettings.PANEL))
            gui.add(setting.name, setting.save());
        snapshot.add("gui", gui);
        return JsonFiles.write(file(active), snapshot);
    }

    /** {@code tags} are separated by commas, {@code date} is the day the file was last written. */
    public record Preview(int accent, int panel, String nick, int enabled, String description, String tags, String date) {}

    /** Read only the named snapshot, never activate it or mutate live settings. */
    public static Preview preview(String name) {
        String stored = find(name);
        if (stored == null) return null;
        JsonObject root = JsonFiles.read(file(stored));
        if (root == null) return null;
        try {
            JsonObject gui = root.getAsJsonObject("gui"), mods = root.getAsJsonObject("modules");
            int i = GuiSettings.THEME.modes.length - 1;
            if (gui != null && gui.has("Flowers")) {
                int index = java.util.Arrays.asList(GuiSettings.THEME.modes).indexOf(gui.get("Flowers").getAsString());
                if (index >= 0) i = index;
            }
            int a = GuiSettings.accent(i), b = GuiSettings.panel(i);
            if (GuiSettings.THEME.modes[i].equals("Custom")) {
                var panel = new dev.pitufos.client.setting.ColorSetting("Panel", "#382C36");
                if (gui != null) panel.load(gui.get(panel.name));
                a = GuiSettings.light(panel.rgb()); b = GuiSettings.dark(panel.rgb());
            }
            int enabled = 0;
            String nick = "";
            if (mods != null) for (var entry : mods.entrySet()) {
                JsonObject mod = entry.getValue().getAsJsonObject();
                if (mod.has("enabled") && mod.get("enabled").getAsBoolean()) enabled++;
                if (entry.getKey().equals("Disguise") && mod.has("settings") && mod.has("enabled") && mod.get("enabled").getAsBoolean()) {
                    JsonObject values = mod.getAsJsonObject("settings");
                    if (values.has("Name")) nick = values.get("Name").getAsString();
                }
            }
            JsonObject about = root.get("about") instanceof JsonObject o ? o : new JsonObject();
            return new Preview(a, b, nick, enabled, about.has("description") ? about.get("description").getAsString() : "",
                about.has("tags") ? about.get("tags").getAsString() : "",
                LocalDate.ofInstant(Files.getLastModifiedTime(file(stored)).toInstant(), ZoneId.systemDefault()).toString());
        } catch (IOException | RuntimeException malformed) { return null; }
    }

    /** Writes a config's file; its description and tags stay unless {@code live} brings new ones. */
    private static boolean store(String name, JsonObject live) {
        JsonObject old = JsonFiles.read(file(name));
        if (old != null && old.has("about")) live.add("about", old.get("about"));
        return JsonFiles.write(file(name), live);
    }

    /** Kept in the config's own file, so they go along when it is copied. */
    public static boolean describe(String name, String description, String tags) {
        String n = find(name);
        JsonObject root = n == null ? null : JsonFiles.read(file(n));
        if (root == null) return false;
        JsonObject about = new JsonObject();
        about.addProperty("description", description);
        about.addProperty("tags", tags);
        root.add("about", about);
        return JsonFiles.write(file(n), root);
    }

    /** A saved config as others get it, see {@link ConfigManager#clean}; null when it cannot be read. */
    static JsonObject share(String name) {
        JsonObject root = exists(name) ? JsonFiles.read(file(find(name))) : null;
        Preview about = preview(name);
        if (root == null || about == null) return null;
        JsonObject out = new JsonObject();
        String author = account().replaceAll("\\W", "_");
        out.addProperty("game", GAME);
        out.addProperty("author", author.substring(0, Math.min(16, author.length())));
        out.addProperty("name", find(name));
        out.addProperty("about", about.description);
        out.addProperty("tags", about.tags);
        out.add("data", ConfigManager.clean(root));
        return out;
    }

    /** Keeps the config of somebody else, without the texts it may bring. Returns the name it got here, null when it could not be saved. */
    static String receive(String name, String description, String tags, JsonObject data) {
        refresh();
        String free = name;
        for (int i = 2; exists(free); i++) free = name + " " + i;
        if (!NAME.matcher(free).matches() || !JsonFiles.write(file(free), ConfigManager.clean(data))) return null;
        ALL.add(free);
        return describe(free, description, tags) ? free : null;
    }

    /** The tags to pick from, the ones of Prestige. */
    public static List<String> tags() { return List.of("Crystal", "Sword", "Legit", "Blatant"); }

    private static String find(String name) {
        for (String n : ALL) if (n.equalsIgnoreCase(name)) return n;
        return null;
    }

    /** Switches to a profile, or goes back to the saved state of the active one. */
    public static boolean load(String name) {
        refresh();
        if (find(name) == null) return false;
        activate(find(name), true);
        return true;
    }

    private static void activate(String name, boolean byHand) {
        if (!name.equals(active)) ConfigManager.save();
        active = name;
        manual = byHand;
        read(!byHand);
        if (active.equalsIgnoreCase(DEFAULT)) writeIndex();
        else ConfigManager.save(); // what the next start reads
    }

    /** Saves the live settings under a name, new or not, and makes it the active profile. */
    public static boolean save(String name) {
        refresh();
        String n = find(name) == null ? name : find(name);
        if (!NAME.matcher(n).matches() || !store(n, ConfigManager.live())) return false;
        ALL.add(n);
        active = n;
        manual = true;
        return ConfigManager.save();
    }

    public static boolean exists(String name) { return find(name) != null; }

    public static boolean delete(String name) {
        String n = find(name);
        if (n == null || n.equalsIgnoreCase(DEFAULT)) return false;
        if (n.equals(active)) activate(DEFAULT, true);
        try {
            Files.deleteIfExists(file(n));
        } catch (IOException e) {
            PitufosClient.LOGGER.error("Could not delete profile {}", n, e);
            return false;
        }
        ALL.remove(n);
        if (n.equals(liveOf)) liveOf = "";
        return writeIndex();
    }

    private Profiles() {}
}
