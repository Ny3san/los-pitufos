package dev.pitufos.client.modules.movement;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;

/** A stronger push from Riptide. {@code TridentItemMixin} asks for both settings. */
public final class TridentBoost extends Module {
    private static TridentBoost self;

    private final NumberSetting boost = add(new NumberSetting("Boost", 2, 0.1, 10, 0.1).suffix("x").desc("Strength of the Riptide push. 1x is vanilla."));
    private final BoolSetting dry = add(new BoolSetting("Out Of Water", true).desc("Riptide also starts on dry land."));

    public TridentBoost() {
        super("Trident Boost", "Flies further with Riptide. Servers with an anticheat notice the extra speed.", Category.MOVEMENT, "Air");
        self = this;
    }

    public static boolean dry() { return self != null && self.isEnabled() && self.dry.on(); }
    public static float strength(float riptide) { return self != null && self.isEnabled() ? riptide * self.boost.flt() : riptide; }
}
