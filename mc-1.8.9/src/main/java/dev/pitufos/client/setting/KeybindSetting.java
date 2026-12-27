package dev.pitufos.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** LWJGL key code, or a mouse button from {@link #MOUSE} on; -1 = none. */
public class KeybindSetting extends Setting<Integer> {
    /** Above every key code. */
    public static final int MOUSE = 256;

    /** What the key does; null when only its owner knows. */
    public final Runnable action;

    public KeybindSetting(String name, int def) { this(name, def, null); }

    public KeybindSetting(String name, int def, Runnable action) {
        super(name, def);
        this.action = action;
    }

    public boolean isDown() {
        int key = get();
        return key >= MOUSE ? Mouse.isButtonDown(key - MOUSE) : key > 0 && Keyboard.isKeyDown(key);
    }

    public String keyName() {
        int key = get();
        if (key < 0) return "Unbound";
        if (key >= MOUSE) return "MB" + (key - MOUSE + 1);
        return switch (key) {
            case Keyboard.KEY_RSHIFT -> "R-Shift";
            case Keyboard.KEY_LSHIFT -> "L-Shift";
            case Keyboard.KEY_RCONTROL -> "R-Ctrl";
            case Keyboard.KEY_LCONTROL -> "L-Ctrl";
            case Keyboard.KEY_RMENU -> "R-Alt";
            case Keyboard.KEY_LMENU -> "L-Alt";
            default -> {
                String name = Keyboard.getKeyName(key);
                yield name == null ? "Key " + key : name;
            }
        };
    }

    @Override public JsonElement save() { return new JsonPrimitive(get()); }
    @Override public void load(JsonElement e) {
        if (e == null || !e.isJsonPrimitive()) return;
        int key = e.getAsInt();
        if (key >= -1 && key < MOUSE + 16) set(key);
    }
}
