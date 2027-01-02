package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;

/** Riptide without water, and a shorter charge. {@code TridentItemMixin} asks for both. */
public final class TridentUtil extends Module {
    private static TridentUtil self;

    private final BoolSetting dry = add(new BoolSetting("No Water", true).desc("Riptide also starts on dry land. Only works where the server does not check it."));
    private final NumberSetting charge = add(new NumberSetting("Charge Time", 500, 0, 500, 50).whole().suffix(" ms").desc("How long you must draw a trident. Vanilla is 500 ms."));

    public TridentUtil() {
        super("TridentUtil", "Riptide without water and faster trident throws. The server can notice it.", Category.DRDONUT, "Player");
        self = this;
    }

    public static boolean dry() { return self != null && self.isEnabled() && self.dry.on(); }
    public static int charge(int ticks) { return self != null && self.isEnabled() ? self.charge.intValue() / 50 : ticks; }
}
