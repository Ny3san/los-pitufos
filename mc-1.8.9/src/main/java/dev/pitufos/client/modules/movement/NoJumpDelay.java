package dev.pitufos.client.modules.movement;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;

/** Shortens the pause vanilla puts between two jumps while the jump key stays down. {@code LivingEntityMixin} asks for it. */
public final class NoJumpDelay extends Module {
    private static NoJumpDelay self;

    private final NumberSetting cooldown = add(new NumberSetting("Cooldown", 0, 0, 450, 50).whole().suffix(" ms").desc("Pause between two jumps. Vanilla is 500 ms."));
    private final NumberSetting variance = add(new NumberSetting("Variance", 0, 0, 200, 50).whole().suffix(" ms").desc("Adds a random pause up to this long to every jump."));

    public NoJumpDelay() {
        super("No Jump Delay", "Jump again as soon as you land while you hold the jump key.", Category.MOVEMENT, "Ground");
        self = this;
    }

    public static int delay(int ticks) {
        if (self == null || !self.isEnabled()) return ticks;
        return Math.min(ticks, self.cooldown.intValue() / 50 + ThreadLocalRandom.current().nextInt(self.variance.intValue() / 50 + 1));
    }
}
