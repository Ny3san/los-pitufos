package net.fabricmc.fabric.api.client.keymapping.v1;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pitufos.dll.mixin.OptionsAccessor;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;

/**
 * Adds keys to the Controls screen of a game that already read its options. The game drops lines it does not know
 * from options.txt when it starts without the DLL, so the keys also live in a file of their own.
 */
public final class KeyMappingHelper {
    private static final Map<KeyMapping, String> SAVED = new LinkedHashMap<>();

    static { ClientTickEvents.END_CLIENT_TICK.register(client -> saveChanged()); }

    public static KeyMapping registerKeyMapping(KeyMapping key) {
        var options = Minecraft.getInstance().options;
        KeyMapping[] keys = Arrays.copyOf(options.keyMappings, options.keyMappings.length + 1);
        keys[keys.length - 1] = key;
        ((OptionsAccessor) options).dll$keyMappings(keys);
        try {
            if (Files.exists(file())) for (String line : Files.readAllLines(file())) {
                if (line.startsWith(key.getName() + ":")) key.setKey(InputConstants.getKey(line.substring(key.getName().length() + 1)));
            }
        } catch (IOException | IllegalArgumentException e) {
            LoggerFactory.getLogger(KeyMappingHelper.class).warn("Could not read {}", file(), e);
        }
        KeyMapping.resetMapping();
        SAVED.put(key, key.saveString());
        return key;
    }

    public static InputConstants.Key getBoundKeyOf(KeyMapping key) { return InputConstants.getKey(key.saveString()); }

    private static void saveChanged() {
        boolean changed = false;
        for (var entry : SAVED.entrySet()) {
            String now = entry.getKey().saveString();
            if (now.equals(entry.getValue())) continue;
            entry.setValue(now);
            changed = true;
        }
        if (!changed) return;
        List<String> lines = SAVED.entrySet().stream().map(e -> e.getKey().getName() + ":" + e.getValue()).toList();
        try {
            Files.createDirectories(file().getParent());
            Files.write(file(), lines);
        } catch (IOException e) {
            LoggerFactory.getLogger(KeyMappingHelper.class).warn("Could not save {}", file(), e);
        }
    }

    private static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("pitufosclient-keys.txt"); }

    private KeyMappingHelper() {}
}
