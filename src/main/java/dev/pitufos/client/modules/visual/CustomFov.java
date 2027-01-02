package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.NumberSetting;

/** A field of view past the limits of the vanilla slider, which keeps its value. */
public final class CustomFov extends Module {
    private static CustomFov instance;
    private final NumberSetting fov = add(new NumberSetting("FOV", 110, 30, 160, 1).whole().suffix("°"));

    public CustomFov() {
        super("Custom FOV", "Field of view from 30 to 160, beyond the vanilla slider.", Category.VISUAL, "World");
        instance = this;
    }

    public static int fov(int vanilla) { return instance != null && instance.isEnabled() ? instance.fov.intValue() : vanilla; }
}
