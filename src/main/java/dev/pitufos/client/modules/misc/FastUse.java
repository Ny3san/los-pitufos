package dev.pitufos.client.modules.misc;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.world.item.BlockItem;

/** Shortens the pause between two uses while the use key stays down. {@code UseDelayMixin} asks for it after each vanilla click. */
public final class FastUse extends Module {
    private static FastUse self;

    private final NumberSetting delay = add(new NumberSetting("Delay", 0, 0, 150, 50).suffix(" ms").desc("Extra pause between two uses. 150 ms is vanilla."));
    private final BoolSetting blocks = add(new BoolSetting("Blocks", true).desc("Place blocks faster."));
    private final BoolSetting items = add(new BoolSetting("Items", true).desc("Use every other item faster, such as XP bottles."));

    public FastUse() {
        super("Fast Use", "Places blocks and uses items faster while you hold the use key. The server can notice it.", Category.MISC, "Items");
        self = this;
    }

    public static int delay(int ticks) {
        if (self == null || !self.isEnabled() || mc.player == null) return ticks;
        var stack = mc.player.getMainHandItem();
        if (stack.isEmpty()) stack = mc.player.getOffhandItem();
        if (stack.isEmpty()) return ticks;
        return (stack.getItem() instanceof BlockItem ? self.blocks : self.items).on() ? 1 + self.delay.intValue() / 50 : ticks;
    }
}
