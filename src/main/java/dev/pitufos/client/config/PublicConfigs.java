package dev.pitufos.client.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.modules.visual.Online;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The configs that players share with everyone, as the Worker in cloudflare/ lists them (configs.js there). Everything
 * runs on the game's thread but the requests. The same class in every version.
 */
public final class PublicConfigs {
    public record Entry(String id, String name, String author, String about, String tags, String date, int downloads, boolean mine) {}

    /** In ms: the text to look for has to stay the same this long. */
    private static final long TYPING = 400;
    private static final List<Entry> FOUND = new ArrayList<>();
    private static String typed = "", asked, status = "";
    private static long typedAt;
    private static int page, request;
    private static boolean more, loading;

    public static List<Entry> found() { return FOUND; }
    public static boolean more() { return more && !loading; }
    public static String status() { return loading ? Lang.tr("Loading...") : status; }

    /** The list is asked for again the next time it shows. */
    public static void refresh() { asked = null; }

    /** In every frame that shows the list. */
    public static void show(String search) {
        long now = System.currentTimeMillis();
        if (!search.equals(typed)) {
            typed = search;
            typedAt = now;
        }
        if (!search.equals(asked) && now - typedAt >= TYPING) load(0);
    }

    public static void next() { load(page + 1); }

    private static void load(int wanted) {
        asked = typed;
        loading = true;
        int own = ++request;
        JsonObject said = ask("list");
        said.addProperty("game", Profiles.GAME);
        said.addProperty("search", typed);
        said.addProperty("page", wanted);
        Online.configs(said, false, (answer, error) -> {
            if (own != request) return; // another text was typed meanwhile
            loading = false;
            page = wanted;
            if (wanted == 0) FOUND.clear();
            more = false;
            status = error;
            if (answer == null) return;
            try {
                for (JsonElement e : answer.getAsJsonArray("configs")) FOUND.add(entry(e.getAsJsonObject()));
                more = answer.get("more").getAsBoolean();
            } catch (RuntimeException broken) {
                PitufosClient.LOGGER.warn("Broken list of configs", broken);
            }
        });
    }

    private static Entry entry(JsonObject o) {
        return new Entry(text(o, "id", 36), text(o, "name", 20), text(o, "author", 16), text(o, "about", 50), text(o, "tags", 60),
            LocalDate.ofInstant(Instant.ofEpochMilli(o.get("changed").getAsLong()), ZoneId.systemDefault()).toString(), o.get("downloads").getAsInt(), o.get("mine").getAsBoolean());
    }

    private static String text(JsonObject o, String key, int most) {
        String s = o.get(key).getAsString().replaceAll("[\u00A7\\p{Cc}\\p{Cf}]", "");
        return s.substring(0, Math.min(most, s.length()));
    }

    /** Puts it among your own, without loading it. {@code told} hears how it went. */
    public static void download(Entry entry, Consumer<String> told) {
        JsonObject said = ask("get");
        said.addProperty("id", entry.id);
        Online.configs(said, false, (answer, error) -> {
            String name = null;
            if (answer != null) try {
                name = Profiles.receive(entry.name, entry.about, entry.tags, answer.getAsJsonObject("data"));
            } catch (RuntimeException broken) {
                PitufosClient.LOGGER.warn("Broken config {}", entry.id, broken);
            }
            told.accept(name != null ? Lang.tr("Saved in Mine as") + " " + name : error.isEmpty() ? Lang.tr("Could not save") + " " + entry.name : error);
        });
    }

    /** One of your own for everyone, or its next version. */
    public static void publish(String name, Consumer<String> told) {
        JsonObject said = Profiles.share(name);
        if (said == null) {
            told.accept(Lang.tr("Could not read the config"));
            return;
        }
        said.addProperty("do", "publish");
        told.accept(Lang.tr("Sending..."));
        Online.configs(said, true, (answer, error) -> {
            if (answer != null) refresh();
            told.accept(answer != null ? Lang.tr("Everyone can download") + " " + name : error);
        });
    }

    public static void delete(Entry entry, Consumer<String> told) {
        JsonObject said = ask("delete");
        said.addProperty("id", entry.id);
        Online.configs(said, true, (answer, error) -> {
            if (answer != null) FOUND.remove(entry);
            told.accept(answer != null ? Lang.tr("Deleted") + " " + entry.name : error);
        });
    }

    private static JsonObject ask(String what) {
        JsonObject said = new JsonObject();
        said.addProperty("do", what);
        return said;
    }

    private PublicConfigs() {}
}
