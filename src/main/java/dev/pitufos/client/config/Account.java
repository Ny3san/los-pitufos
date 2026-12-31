package dev.pitufos.client.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;

/**
 * The Discord account the saved configs belong to. The link is one per PC: every game folder and version then uses the
 * folder of that account, {@code .pitufosclient/<account id>/} in the user's home, instead of its own config folder.
 * shortcut: this PC only, and with two games open the last one to save wins; more needs a server with a real Discord login.
 */
final class Account {
    /** In a game folder: its configs were already taken into an account. */
    private static final String TAKEN = "linked";
    /** Null while no account is linked. The name is empty when the link is older than it. */
    private static String id, name = "";

    static boolean linked() { return id != null; }

    static String id() { return id; }

    static String name() { return name; }

    static boolean is(String other) { return other.equals(id); }

    /** Test runs keep away from the player's own configs. */
    private static Path home() {
        FabricLoader loader = FabricLoader.getInstance();
        return loader.isDevelopmentEnvironment() ? loader.getGameDir().resolve("pitufos-account") : Path.of(System.getProperty("user.home"), ".pitufosclient");
    }

    private static Path link() { return home().resolve("discord.json"); }

    /** The client's account folder, holding the Discord link and every linked game's configs. */
    static Path base() { return home(); }

    private static Path folder(String account, Path local) { return home().resolve(account).resolve(local.getFileName()); }

    /** Where the configs of this game folder are kept. */
    static Path dir(Path local) { return id == null ? local : folder(id, local); }

    /** The id becomes a folder name. */
    private static boolean valid(String account) { return account.matches("\\d{1,20}"); }

    /** Reads the link, which another game folder may have made. */
    static void start(Path local) {
        JsonObject saved = JsonFiles.read(link());
        if (saved == null) return;
        try {
            String account = saved.get("id").getAsString();
            if (!valid(account)) throw new IOException("bad account in " + link());
            id = account;
            if (saved.has("name")) name = saved.get("name").getAsString();
            take(local, dir(local));
        } catch (IOException | RuntimeException e) {
            PitufosClient.LOGGER.error("Could not take the configs of {} into the Discord account", local, e);
        }
    }

    static boolean link(String account, String called, Path local) {
        if (!valid(account)) return false;
        try {
            take(local, folder(account, local));
        } catch (IOException | RuntimeException e) {
            PitufosClient.LOGGER.error("Could not link the configs to the Discord account", e);
            return false;
        }
        JsonObject saved = new JsonObject();
        saved.addProperty("id", account);
        saved.addProperty("name", called);
        if (!JsonFiles.write(link(), saved)) return false;
        id = account;
        name = called;
        return true;
    }

    /** Copies the configs of a game folder into an account, once. Nothing is lost: when a name is taken by other settings, the copy gets a number. */
    static void take(Path local, Path account) throws IOException {
        Path taken = local.resolve(TAKEN), profiles = account.resolve("profiles"), index = account.resolve("profiles.json");
        if (!Files.isDirectory(local.resolve("profiles")) || Files.exists(taken)) return;
        JsonObject mine = read(local.resolve("profiles.json")), live = read(local.resolve("live.json")), theirs = read(index);
        JsonObject servers = new JsonObject();
        if (mine != null && mine.has("profiles")) servers = mine.getAsJsonObject("profiles");
        JsonObject added = new JsonObject();
        try (var files = Files.newDirectoryStream(local.resolve("profiles"), "*.json")) {
            for (Path f : files) {
                JsonObject config = read(f);
                if (config == null) continue;
                String name = f.getFileName().toString().replaceAll("\\.json$", "");
                if (put(profiles, name, config) && servers.has(name)) added.add(name, servers.get(name));
            }
        }
        if (theirs == null) {
            if (live != null) write(account.resolve("live.json"), live);
            if (mine != null) write(index, mine);
        } else if (mine != null) {
            // unsaved changes of a named config are a config of their own here
            String of = mine.has("live") ? mine.get("live").getAsString() : "";
            if (live != null && !of.isEmpty()) put(profiles, of, live);
            JsonObject all = theirs.has("profiles") ? theirs.getAsJsonObject("profiles") : new JsonObject();
            for (var e : added.entrySet()) if (!all.has(e.getKey())) all.add(e.getKey(), e.getValue());
            theirs.add("profiles", all);
            JsonArray friends = theirs.has("friends") ? theirs.getAsJsonArray("friends") : new JsonArray();
            Set<String> known = new HashSet<>();
            for (JsonElement f : friends) known.add(friend(f));
            if (mine.has("friends")) for (JsonElement f : mine.getAsJsonArray("friends")) if (known.add(friend(f))) friends.add(f);
            theirs.add("friends", friends);
            write(index, theirs);
        }
        Files.createFile(taken);
    }

    /** Older versions saved plain names. */
    private static String friend(JsonElement e) {
        return (e.isJsonObject() ? e.getAsJsonObject().get("name") : e).getAsString().toLowerCase(java.util.Locale.ROOT);
    }

    /** True when the config got its own name. */
    private static boolean put(Path profiles, String name, JsonObject config) throws IOException {
        String free = name;
        for (int i = 2; Files.exists(profiles.resolve(free + ".json")); i++) {
            if (config.equals(read(profiles.resolve(free + ".json")))) return false;
            free = name.substring(0, Math.min(name.length(), 28)) + " " + i;
        }
        write(profiles.resolve(free + ".json"), config);
        return free.equals(name);
    }

    /** Null when the file is missing or broken; one that may be fine but cannot be read now stops the copy, for another try at the next start. */
    private static JsonObject read(Path file) throws IOException {
        JsonObject json = JsonFiles.read(file);
        if (json == null && Files.exists(file)) throw new IOException("cannot read " + file);
        return json;
    }

    private static void write(Path file, JsonObject json) throws IOException {
        if (!JsonFiles.write(file, json)) throw new IOException("cannot write " + file);
    }

    private Account() {}
}
