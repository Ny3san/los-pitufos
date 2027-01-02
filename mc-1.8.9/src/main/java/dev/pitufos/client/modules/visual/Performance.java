package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.ChunkScan;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import net.minecraft.block.entity.BeaconBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EnderCrystalEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.FishingBobberEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.entity.projectile.ThrownEntity;

/** Leaves out drawing that costs FPS and shows little. Each option is read by the mixin of the same feature. */
public final class Performance extends Module {
    private static final long STATS_NANOS = 250_000_000;
    private static final int NEAR = 32 * 32;
    private static Performance instance;
    private final HeaderSetting hDraw = add(new HeaderSetting("Drawing"));
    private final NumberSetting entityRange = add(new NumberSetting("Entity Distance", 48, 16, 256, 8).suffix("m")
        .desc("Hides mobs, drops, item frames and minecarts farther away. Players, crystals and projectiles always show."));
    private final NumberSetting particles = add(new NumberSetting("Particles", 50, 0, 100, 10).whole().suffix("%").desc("How many of the particles are drawn."));
    private final BoolSetting nearBlockEntities = add(new BoolSetting("Near Block Entities", true).desc("Hides chests, signs, heads and banners past 32 blocks. ESPs still work."));
    public final BoolSetting singleDrops = add(new BoolSetting("Single Dropped Items", true).desc("Draws one model per dropped stack instead of up to five."));
    public final BoolSetting noGlint = add(new BoolSetting("No Enchant Glint", false).desc("Skips the second draw that adds the enchantment shine."));
    private final HeaderSetting hClient = add(new HeaderSetting("Client"));
    private final NumberSetting scanBudget = add(new NumberSetting("Scan Budget", 2, 0.5, 8, 0.5).suffix(" ms")
        .desc("Longest time one block search may take at once. Lower: smoother game, bases and ores show up later."));
    private final BoolSetting stats = add(new BoolSetting("Show Stats", false).desc("FPS, and the time this client takes per frame and for its block searches."));
    private String text = "";
    private long nextText, moduleNanos;

    public Performance() {
        super("Performance", "More FPS: skips far mobs, half of the particles and other small things.", Category.VISUAL, "Screen");
        instance = this;
    }

    @Override public void onTick() { ChunkScan.budgetNanos = Math.round(scanBudget.dbl() * 1e6); }
    @Override public void onDisable() { ChunkScan.budgetNanos = ChunkScan.BUDGET_NANOS; }

    /** False until the modules exist: some hooks already run on the title screen. */
    public static boolean on(Function<Performance, BoolSetting> option) { return instance != null && instance.isEnabled() && option.apply(instance).on(); }

    /** Mixin hook: an entity not worth drawing from this camera position. */
    public static boolean tooFar(Entity e, double x, double y, double z) {
        if (instance == null || !instance.isEnabled() || e instanceof PlayerEntity || e instanceof EnderCrystalEntity || e instanceof ArrowEntity || e instanceof ThrownEntity
            || e instanceof ProjectileEntity || e instanceof FishingBobberEntity) return false;
        double range = instance.entityRange.dbl();
        return e.squaredDistanceTo(x, y, z) > range * range && !(e.rider instanceof PlayerEntity);
    }

    /** Mixin hook: squared distance up to which a block entity shows. The beam of a beacon stays. */
    public static double viewDistance(BlockEntity block, double vanilla) { return on(m -> m.nearBlockEntities) && !(block instanceof BeaconBlockEntity) ? Math.min(NEAR, vanilla) : vanilla; }

    public static boolean skipsParticle() { return instance != null && instance.isEnabled() && ThreadLocalRandom.current().nextInt(100) >= instance.particles.intValue(); }

    /** How long all modules took to draw this frame. */
    public static void measured(long nanos) { if (instance != null) instance.moduleNanos += (nanos - instance.moduleNanos) / 8; }

    @Override public void onRenderHud(Canvas c) {
        if (!stats.on()) return;
        UiAtlas.prepare();
        long now = System.nanoTime();
        if (now >= nextText) {
            nextText = now + STATS_NANOS;
            text = String.format(Locale.ROOT, "%d FPS   modules %.2f ms   scans %.2f ms", Minecraft.getCurrentFps(), moduleNanos / 1e6, ChunkScan.lastNanos / 1e6);
        }
        int x = c.width - UiAtlas.width(text, 0.9f) - 4, y = c.height - 60; // above the food and the armor
        UiAtlas.text(c, text, x + 1, y + 1, 0xB0000000, 0.9f);
        UiAtlas.text(c, text, x, y, 0xFFC8CCD8, 0.9f);
    }
}
