package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.item.BlockItem;

/** Shortens the pause between two uses while the use key stays down. {@code MinecraftMixin} asks for it after each vanilla click. */
public final class FastUse extends Module {
    private static FastUse self;

    private final NumberSetting delay = add(new NumberSetting("Delay", 0, 0, 150, 50).whole().suffix(" ms").desc("Extra pause between two uses. 150 ms is vanilla."));
    private final NumberSetting variance = add(new NumberSetting("Variance", 0, 0, 150, 50).whole().suffix(" ms").desc("Adds a random pause up to this long to every use."));
    private final NumberSetting start = add(new NumberSetting("Start After", 0, 0, 1000, 50).whole().suffix(" ms").desc("Hold the use key this long before it gets faster."));
    private final BoolSetting blocks = add(new BoolSetting("Blocks", true).desc("Place blocks faster."));
    private final BoolSetting items = add(new BoolSetting("Items", true).desc("Use every other item faster, such as XP bottles."));

    public FastUse() {
        super("Fast Use", "Places blocks and uses items faster while you hold the use key. The server can notice it.", Category.MISC, "Items");
        self = this;
    }

    private int held;

    @Override public void onPreTick() { held = mc.options.useKey.isPressed() ? held + 1 : 0; }

    public static int delay(int ticks) {
        if (self == null || !self.isEnabled() || mc.player == null || self.held < self.start.intValue() / 50) return ticks;
        var stack = mc.player.inventory.getSelectedItem();
        if (stack == null) return ticks;
        return (stack.getItem() instanceof BlockItem ? self.blocks : self.items).on() ? 1 + self.delay.intValue() / 50 + ThreadLocalRandom.current().nextInt(self.variance.intValue() / 50 + 1) : ticks;
    }
}
