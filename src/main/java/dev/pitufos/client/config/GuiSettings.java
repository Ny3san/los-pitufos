package dev.pitufos.client.config;

import dev.pitufos.client.setting.*;
import java.util.List;

/** Settings of the ClickGUI itself (shown in the "Client settings" drawer). */
public final class GuiSettings {
    public static final NumberSetting TRANSLUCENCY = new NumberSetting("Translucency", 97, 30, 100, 1).suffix("%");
    public static final NumberSetting DIM = new NumberSetting("Background Dim", 90, 0, 90, 1).suffix("%");
    /** How strong the gradient of the background is: 0 is one flat colour, 100 starts at the light tone of the theme. */
    public static final NumberSetting GRADIENT = new NumberSetting("Gradient", 50, 0, 100, 1).suffix("%");
    public static final BoolSetting FOG = new BoolSetting("Fog", false);
    public static final BoolSetting PARTICLES = new BoolSetting("Particles", true);
    public static final BoolSetting REDUCE_MOTION = new BoolSetting("Reduce Motion", false)
        .desc("Keep the menu still.");
    public static final BoolSetting SHOW_PERF = new BoolSetting("Show FPS / VSync", true);
    public static final BoolSetting SHOW_DESC = new BoolSetting("Show Descriptions", true);
    /** The Grid | List buttons above the modules of the classic menu. */
    public static final BoolSetting GRID = new BoolSetting("Grid View", true);
    public static final NumberSetting CLICK_SOUND = new NumberSetting("Click Sound", 50, 0, 100, 5).suffix("%")
        .desc("Volume of the on/off switches in this menu. 0 is silent.");
    /** The one colour of the Custom theme; its light and dark tones come from it. "Panel" is its name in saved configs. */
    public static final ColorSetting PANEL = new ColorSetting("Panel", "#382C36");
    public static final ModeSetting THEME = new ModeSetting("Flowers", "Custom",
        "Sakura", "Rose", "Sunflower", "Lavender", "Cornflower", "Snowdrop", "Custom");
    private static final int[] FLOWERS = {0xFFFF65AC, 0xFFFF5267, 0xFFFFAD38, 0xFFB28AFF, 0xFF619DFF, 0xFF58DBAB};
    private static final int[] GLASS = {0xFF392334, 0xFF361922, 0xFF392916, 0xFF29213F, 0xFF162A46, 0xFF12372F};

    public static int accent(int i) { return i < FLOWERS.length ? FLOWERS[i] : light(custom()); }
    public static int panel(int i) { return i < GLASS.length ? GLASS[i] : dark(custom()); }
    public static int panel() { return readable(panel(THEME.index())); }
    /** The gradient of a panel: the chosen colour at the top, its dark tone below. */
    public static int panelTop() { return THEME.is("Custom") ? readable(custom()) : panel(); }
    public static int panelBottom() { return THEME.is("Custom") ? panel() : dev.pitufos.client.render.Colors.lerp(panel(), 0xFF000000, 0.45f); }

    /** The top colour of a gradient at the chosen strength; {@code top} itself is the middle of the slider. */
    public static int gradientTop(int top, int bottom) {
        float strength = GRADIENT.flt() / 50;
        if (strength <= 1) return dev.pitufos.client.render.Colors.lerp(bottom, top, strength);
        return dev.pitufos.client.render.Colors.lerp(top, readable(accent(THEME.index())) & 0xFFFFFF | 0xD7000000, strength - 1);
    }

    private static int custom() {
        return 0xFF000000 | (reducedMotion() ? PANEL.r << 16 | PANEL.g << 8 | PANEL.b : PANEL.rgb());
    }

    /** Saturation down 61.8%, brightness at 81%: HSB worked out per channel, so a frame allocates nothing. */
    public static int light(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255, max = Math.max(r, Math.max(g, b));
        return 0xFF000000 | lightChannel(r, max) << 16 | lightChannel(g, max) << 8 | lightChannel(b, max);
    }
    private static int lightChannel(int v, int max) {
        return Math.round(255 * 0.81f * (max == 0 ? 1 : 0.618f + 0.382f * v / max));
    }

    /** Brightness times 0.382, same hue and saturation. */
    public static int dark(int rgb) { return dev.pitufos.client.render.Colors.lerp(rgb | 0xFF000000, 0xFF000000, 0.618f); }

    /** Darkened until the white text on it can be read. */
    private static int readable(int rgb) {
        int light = (rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255);
        return light <= 950 ? rgb : dev.pitufos.client.render.Colors.lerp(rgb, 0xFF000000, 1 - 950f / light);
    }

    public static final List<Setting<?>> ALL = List.of(TRANSLUCENCY, DIM, GRADIENT, FOG, PARTICLES, REDUCE_MOTION, SHOW_PERF, SHOW_DESC, GRID, CLICK_SOUND, PANEL, THEME);
    public static final List<Setting<?>> LOOK = List.of(TRANSLUCENCY, DIM, GRADIENT, FOG, PARTICLES, REDUCE_MOTION);
    public static final List<Setting<?>> GENERAL = List.of(SHOW_PERF, SHOW_DESC, CLICK_SOUND);

    /** Which of the two menus opens. Not in ALL: loading or resetting a config must not swap the interface. */
    public static final BoolSetting V2 = new BoolSetting("Pitufos v2", false);

    /** Not in ALL: loading or resetting a config must not change the language. */
    public static final ModeSetting LANGUAGE = new ModeSetting("Language", Lang.ENGLISH, Lang.ENGLISH, Lang.PORTUGUESE)
        .desc("Language of the settings and descriptions. Module names stay in English.");

    public static boolean reducedMotion() {
        return REDUCE_MOTION.on();
    }

    private GuiSettings() {}
}
