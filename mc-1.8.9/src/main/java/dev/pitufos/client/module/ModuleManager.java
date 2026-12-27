package dev.pitufos.client.module;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.pitufos.client.setting.*;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** The modules of the 26.2 client with their settings, read from {@code pitufos-modules.json}. */
public final class ModuleManager {
    private final List<Module> modules = new ArrayList<>();

    public ModuleManager() {
        try (var in = new InputStreamReader(ModuleManager.class.getResourceAsStream("/pitufos-modules.json"), StandardCharsets.UTF_8)) {
            for (JsonElement e : new JsonParser().parse(in).getAsJsonArray()) modules.add(module(e.getAsJsonObject()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Module module(JsonObject o) {
        Module m = new Module(text(o, "name"), text(o, "description"), Category.valueOf(text(o, "category")), text(o, "group"));
        Map<String, Setting<?>> byName = new HashMap<>();
        for (JsonElement e : o.getAsJsonArray("settings")) {
            Setting<?> s = setting(e.getAsJsonObject());
            m.settings.add(s);
            byName.put(s.name, s);
        }
        int i = 0;
        for (JsonElement e : o.getAsJsonArray("settings")) {
            Setting<?> s = m.settings.get(i++);
            if (e.getAsJsonObject().has("desc")) s.description = text(e.getAsJsonObject(), "desc");
            JsonObject when = e.getAsJsonObject().getAsJsonObject("when");
            if (when == null) continue;
            Map<Setting<?>, Set<String>> shown = new HashMap<>();
            for (var rule : when.entrySet()) shown.put(byName.get(rule.getKey()), Set.of(texts(rule.getValue().getAsJsonArray())));
            s.visibleWhen(() -> shown.entrySet().stream().allMatch(rule -> rule.getValue().contains(rule.getKey().get().toString())));
        }
        return m;
    }

    private static Setting<?> setting(JsonObject o) {
        String name = text(o, "name"), type = text(o, "type");
        return switch (type) {
            case "Header" -> new HeaderSetting(name);
            case "Bool" -> new BoolSetting(name, o.get("def").getAsBoolean());
            case "Number" -> new NumberSetting(name, number(o, "def"), number(o, "min"), number(o, "max"), number(o, "step")).suffix(text(o, "suffix"));
            case "Range" -> new RangeSetting(name, (int) number(o, "low"), (int) number(o, "high"), (int) number(o, "min"), (int) number(o, "max")).suffix(text(o, "suffix"));
            case "Mode" -> new ModeSetting(name, text(o, "def"), texts(o.getAsJsonArray("modes")));
            case "Color" -> new ColorSetting(name, text(o, "def"));
            case "Text" -> new TextSetting(name, text(o, "def"), (int) number(o, "max"));
            case "Keybind" -> new KeybindSetting(name, -1);
            case "ItemList" -> new ItemListSetting(name);
            default -> throw new IllegalArgumentException(type);
        };
    }

    private static String text(JsonObject o, String key) { return o.get(key).getAsString(); }
    private static double number(JsonObject o, String key) { return o.get(key).getAsDouble(); }

    private static String[] texts(JsonArray list) {
        String[] out = new String[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).getAsString();
        return out;
    }

    public List<Module> all() { return modules; }

    public static List<Module> filter(List<Module> modules, Category current, String query) {
        if (query.isBlank()) return modules.stream().filter(m -> m.category == current).toList();
        String[] words = query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        List<Module> out = matching(modules, words, ModuleManager::searchableName);
        // Without such a name: the game mode, the category or the description.
        if (out.isEmpty()) out = matching(modules, words, m -> searchableName(m) + " " + m.category.label + " " + m.group + " " + m.description);
        return out;
    }

    private static List<Module> matching(List<Module> modules, String[] words, Function<Module, String> text) {
        return modules.stream().filter(m -> matches(text.apply(m), words)).sorted(Comparator.comparing(m -> m.category)).toList();
    }

    private static String searchableName(Module m) { return m.displayName + " " + m.name.replace(" ", ""); }

    private static boolean matches(String text, String[] words) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String word : words) if (!lower.contains(word)) return false;
        return true;
    }

    public int activeCount() {
        int n = 0;
        for (Module m : modules) if (m.isEnabled()) n++;
        return n;
    }
}
