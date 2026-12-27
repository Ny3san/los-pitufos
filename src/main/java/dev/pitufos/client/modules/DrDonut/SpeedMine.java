package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Finishes blocks before they are fully mined. {@code MultiPlayerGameModeMixin} asks for both values. */
public final class SpeedMine extends Module {
    private static SpeedMine self;

    private final NumberSetting breakAt = add(new NumberSetting("Break At", 70, 30, 100, 1).suffix("%")
        .desc("Tells the server a block is done at this progress. Servers accept about 70; lower values bring the block back."));
    private final BoolSetting noDelay = add(new BoolSetting("Skip Break Delay", true).desc("No pause of 250 ms between two blocks."));
    private final BoolSetting instantDelay = add(new BoolSetting("Keep Instant Delay", true).desc("Keeps the pause for blocks that break at once."));

    public SpeedMine() {
        super("SpeedMine", "Mines stone and ores faster. The server can notice it.", Category.DRDONUT, "Player");
        instantDelay.visibleWhen(noDelay::on);
        self = this;
    }

    private static boolean works(BlockState state) {
        return self != null && self.isEnabled() && !state.isAir() && !state.is(Blocks.SPAWNER)
            && (state.is(Blocks.GRAVEL) || !state.is(BlockTags.MINEABLE_WITH_AXE) && !state.is(BlockTags.MINEABLE_WITH_SHOVEL));
    }

    public static float progress(BlockState state, float perTick) { return works(state) ? perTick / (self.breakAt.flt() / 100) : perTick; }

    public static boolean skipsDelay(BlockState state, float perTick) {
        return works(state) && self.noDelay.on() && (!self.instantDelay.on() || perTick < 1);
    }
}
