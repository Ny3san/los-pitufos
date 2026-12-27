package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import java.util.Arrays;

public final class Fullbright extends Module {
    private static Fullbright instance;

    public Fullbright() {
        super("Fullbright", "Lights up dark areas without changing your video settings.", Category.VISUAL, "World");
        instance = this;
    }

    /** Mixin hook: the light of every sky and block level, before it goes to the graphics card. */
    public static void light(int[] levels) { if (instance.isEnabled()) Arrays.fill(levels, -1); }
}
