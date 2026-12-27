package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.render.platform.GlStateManager;

/** Position, angle and size of the item in the player's own hand. */
public final class ViewModel extends Module {
    /** Where vanilla holds an item in front of the camera. */
    private static final float HAND_X = 0.56f, HAND_Y = -0.52f, HAND_Z = -0.72f;
    private static ViewModel instance;
    private final NumberSetting x = offset("Position X", "Moves the item to the right, or to the left below 0.");
    private final NumberSetting y = offset("Position Y", "Moves the items up or down.");
    private final NumberSetting z = offset("Position Z", "Moves the items towards you, or away below 0.");
    private final NumberSetting pitch = angle("Pitch", "Tilts the items forwards or backwards.");
    private final NumberSetting yaw = angle("Yaw", "Turns the items inwards or outwards.");
    private final NumberSetting roll = angle("Roll", "Tilts the items sideways.");
    private final NumberSetting size = add(new NumberSetting("Item Size", 1, 0.1, 2, 0.05).suffix("x").desc("Size of the item in your main hand."));
    private final NumberSetting swing = add(new NumberSetting("Swing Speed", 1, 0.2, 3, 0.1).suffix("x")
        .desc("Speed of the swing you see. Your attacks stay as fast as before."));

    public ViewModel() {
        super("ViewModel", "Moves, turns and resizes the item in your hand.", Category.VISUAL, "Appearance");
        instance = this;
    }

    private NumberSetting offset(String name, String description) { return add(new NumberSetting(name, 0, -1, 1, 0.01).desc(description)); }
    private NumberSetting angle(String name, String description) { return add(new NumberSetting(name, 0, -180, 180, 1).suffix("°").desc(description)); }

    /** Mixin hook: before vanilla puts the item in the hand. */
    public static void apply() {
        ViewModel v = instance;
        if (!v.isEnabled()) return;
        GlStateManager.translatef(HAND_X + v.x.flt(), HAND_Y + v.y.flt(), HAND_Z + v.z.flt());
        GlStateManager.rotatef(v.pitch.flt(), 1, 0, 0);
        GlStateManager.rotatef(v.yaw.flt(), 0, 1, 0);
        GlStateManager.rotatef(v.roll.flt(), 0, 0, 1);
        GlStateManager.scalef(v.size.flt(), v.size.flt(), v.size.flt());
        GlStateManager.translatef(-HAND_X, -HAND_Y, -HAND_Z);
    }

    /** Mixin hook: ticks the swing of the player's own arm takes on the screen. */
    public static int swingTicks(int ticks) { return instance.isEnabled() ? Math.max(1, Math.round(ticks / instance.swing.flt())) : ticks; }
}
