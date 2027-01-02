package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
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
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;

/** Leaves out drawing that costs FPS and shows little. Each option is read by the mixin of the same feature. */
public final class Performance extends Module {
    private static final long STATS_NANOS = 250_000_000;
    private static Performance instance;

    private final HeaderSetting hDraw = add(new HeaderSetting("Drawing"));
    private final NumberSetting entityRange = add(new NumberSetting("Entity Distance", 48, 16, 256, 8).suffix("m")
        .desc("Hides mobs, drops, item frames and minecarts farther away. Players, crystals and projectiles always show."));
    private final NumberSetting particles = add(new NumberSetting("Particles", 50, 0, 100, 10).whole().suffix("%").desc("How many of the particles are drawn."));
    public final BoolSetting nearBlockEntities = add(new BoolSetting("Near Block Entities", true).desc("Hides chests, signs, heads and banners past 32 blocks. ESPs still work."));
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
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR,
            Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "performance"), (gui, delta) -> draw(gui));
    }

    @Override public void onTick() {
        ChunkScan.budgetNanos = Math.round(scanBudget.dbl() * 1e6);
        if (!stats.on()) UiAtlas.releaseWorld(this);
    }

    @Override public void onDisable() {
        ChunkScan.budgetNanos = ChunkScan.BUDGET_NANOS;
        UiAtlas.releaseWorld(this);
    }

    /** False until the modules exist: some hooks already run on the title screen. */
    public static boolean on(Function<Performance, BoolSetting> option) { return instance != null && instance.isEnabled() && option.apply(instance).on(); }

    /** Mixin hook: an entity not worth drawing from this camera position. */
    public static boolean tooFar(Entity e, double x, double y, double z) {
        Performance m = instance;
        if (m == null || !m.isEnabled() || e instanceof Player || e instanceof EndCrystal || e instanceof Projectile) return false;
        double range = m.entityRange.dbl();
        return e.distanceToSqr(x, y, z) > range * range && !(e.getFirstPassenger() instanceof Player);
    }

    public static boolean skipsParticle() {
        Performance m = instance;
        return m != null && m.isEnabled() && ThreadLocalRandom.current().nextInt(100) >= m.particles.intValue();
    }

    /** How long all modules took to draw this frame. */
    public static void measured(long nanos) { if (instance != null) instance.moduleNanos += (nanos - instance.moduleNanos) / 8; }

    private void draw(GuiGraphicsExtractor c) {
        if (!isEnabled() || !stats.on() || dev.pitufos.client.modules.misc.StreamerMode.hidingHud()) return;
        UiAtlas.prepareWorld(this);
        long now = System.nanoTime();
        if (now >= nextText) {
            nextText = now + STATS_NANOS;
            text = String.format(Locale.ROOT, "%d FPS   modules %.2f ms   scans %.2f ms", mc.getFps(), moduleNanos / 1e6, ChunkScan.lastNanos() / 1e6);
        }
        int x = c.guiWidth() - UiAtlas.width(text, 0.9f) - 4, y = c.guiHeight() - 34; // above the hotbar
        UiAtlas.text(c, text, x + 1, y + 1, 0xB0000000, 0.9f);
        UiAtlas.text(c, text, x, y, 0xFFC8CCD8, 0.9f);
    }
}
