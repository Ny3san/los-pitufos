package dev.pitufos.client.config;

import com.google.gson.JsonParser;
import dev.pitufos.client.memory.Layers;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** The language of the settings and descriptions. The code has the English text, {@code pt.json} the Portuguese one for each. */
public final class Lang {
    public static final String ENGLISH = "English", PORTUGUESE = "Portugu\u00EAs";
    private static Map<String, String> portuguese;

    static { Layers.onRelease(Layers.Layer.GUI, () -> portuguese = null); }

    /** The text to draw for {@code english}. Names of modules, and texts without a translation, stay as they are. */
    public static String tr(String english) {
        if (!GuiSettings.LANGUAGE.is(PORTUGUESE)) return english;
        if (portuguese == null) portuguese = read();
        return portuguese.getOrDefault(english, english);
    }

    private static Map<String, String> read() {
        Map<String, String> texts = new HashMap<>();
        try (var in = new InputStreamReader(Lang.class.getResourceAsStream("/assets/pitufosclient/pt.json"), StandardCharsets.UTF_8)) {
            for (var e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) texts.put(e.getKey(), e.getValue().getAsString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return texts;
    }

    private Lang() {}
}
