package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.material.Material;

/** Finishes blocks before they are fully mined. {@code ClientPlayerInteractionManagerMixin} asks for both values. */
public final class SpeedMine extends Module {
    private static SpeedMine self;
    /** What an axe or a shovel mines. */
    private static final Set<Material> SOFT = Set.of(Material.AIR, Material.WOOD, Material.PUMPKIN, Material.GRASS, Material.DIRT, Material.SAND, Material.CLAY,
        Material.SNOW, Material.SNOW_LAYER);

    private final NumberSetting breakAt = add(new NumberSetting("Break At", 70, 30, 100, 1).suffix("%")
        .desc("Tells the server a block is done at this progress. Servers accept about 70; lower values bring the block back."));
    private final BoolSetting noDelay = add(new BoolSetting("Skip Break Delay", true).desc("No pause of 250 ms between two blocks."));
    private final BoolSetting instantDelay = add(new BoolSetting("Keep Instant Delay", true).desc("Keeps the pause for blocks that break at once."));

    public SpeedMine() {
        super("SpeedMine", "Mines stone and ores faster. The server can notice it.", Category.DRDONUT, "Player");
        instantDelay.visibleWhen(noDelay::on);
        self = this;
    }

    private static boolean works(Block block) {
        return self != null && self.isEnabled() && block != Blocks.MOB_SPAWNER && (block == Blocks.GRAVEL || !SOFT.contains(block.getMaterial()));
    }

    public static float progress(Block block, float perTick) { return works(block) ? perTick / (self.breakAt.flt() / 100) : perTick; }

    public static boolean skipsDelay(Block block, float perTick) { return works(block) && self.noDelay.on() && (!self.instantDelay.on() || perTick < 1); }
}
