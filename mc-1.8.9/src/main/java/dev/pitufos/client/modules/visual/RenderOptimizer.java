package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.lang.reflect.Method;
import java.util.function.Function;
import net.minecraft.entity.living.LivingEntity;

/** Each option is read by the mixin of the same feature; none of them touches a packet. */
public final class RenderOptimizer extends Module {
    private static RenderOptimizer instance;
    private final HeaderSetting hEffects = add(new HeaderSetting("Effects"));
    public final BoolSetting hurtCam = option("Hurt Cam", "Removes the hurt-cam shake on damage.");
    public final BoolSetting fire = option("Fire", "Removes the fire overlay while burning.");
    public final BoolSetting particles = option("Particles", "Removes all particles.");
    public final BoolSetting backgroundTint = option("Background Tint", "Removes the dark tint behind GUI screens.");
    public final BoolSetting removeWeather = option("Remove Weather", "Removes rain and snow.");
    private final HeaderSetting hHud = add(new HeaderSetting("HUD"));
    public final BoolSetting noScoreboard = option("No Scoreboard", "Hides the scoreboard.");
    public final BoolSetting noTitle = option("No Title", "Hides title text.");
    public final BoolSetting noHotbarText = option("No Hotbar Text", "Hides hotbar item names.");
    private final HeaderSetting hModels = add(new HeaderSetting("Items"));
    public final BoolSetting noAnimation = option("No Animation", "Freezes swings, item use, block cracks, walking, chests and moving textures.");
    public final BoolSetting noScreenAnimation = option("No Screen Animation", "Removes the elder guardian face and the nausea/portal warp.");
    private final HeaderSetting hArmor = add(new HeaderSetting("Armor"));
    private final BoolSetting clearArmor = option("Transparent Armor", "Makes your own armor see-through, only on your screen. Faded pieces lose their enchantment shine.");
    private final NumberSetting armorTransparency = add(new NumberSetting("Armor Transparency", 50, 0, 100, 5).suffix("%")
        .desc("0% is normal armor, 100% hides it."));
    /** Boots first, as the game counts the armor slots. */
    private final BoolSetting[] pieces = new BoolSetting[4];

    public RenderOptimizer() {
        super("Render Optimizer", "Adjust effects, HUD elements and rendering performance.", Category.VISUAL, "Screen");
        String[] names = {"Boots", "Leggings", "Chestplate", "Helmet"};
        for (int i = 3; i >= 0; i--) pieces[i] = add(new BoolSetting(names[i], true).desc("Apply the transparency to this piece."));
        instance = this;
    }

    /** The name this module had when existing configs were saved. */
    @Override public String configKey() { return "CleanView"; }

    private BoolSetting option(String name, String description) { return add(new BoolSetting(name, false).desc(description)); }

    /** Mixin hook: opacity of a worn armor piece, 0 (hidden) to 1 (vanilla). Only the local player's armor fades. */
    public static float armorAlpha(LivingEntity wearer, int slot) {
        return on(m -> m.clearArmor) && wearer == mc.player && instance.pieces[slot - 1].on() ? 1 - instance.armorTransparency.flt() / 100 : 1;
    }

    /** Argentum draws all players in one pass without blending; found once, null without that mod. */
    private static final Method BATCH, LEAVE_BATCH;
    static {
        Method batch = null, leave = null;
        try {
            Class<?> capture = Class.forName("dev.rdh.argentum.impl.render.entity.instancing.EntityCapture");
            batch = capture.getMethod("current");
            leave = capture.getMethod("finish");
        } catch (ReflectiveOperationException e) { batch = null; } // not installed, or another version
        BATCH = batch;
        LEAVE_BATCH = leave;
    }

    /** Mixin hook, before a model is drawn: one with see-through armor is drawn on its own, body first. */
    public static void drawAlone(LivingEntity wearer) {
        if (BATCH == null) return;
        for (int slot = 1; slot <= 4; slot++) {
            float alpha = armorAlpha(wearer, slot);
            if (alpha == 0 || alpha == 1) continue;
            try {
                Object batch = BATCH.invoke(null);
                if (batch != null) LEAVE_BATCH.invoke(batch);
            } catch (ReflectiveOperationException e) { PitufosClient.LOGGER.warn("Argentum keeps the armor solid", e); }
            return;
        }
    }

    /** False until the modules exist: some hooks already run on the title screen. */
    public static boolean on(Function<RenderOptimizer, BoolSetting> option) { return instance != null && instance.isEnabled() && option.apply(instance).on(); }
}
