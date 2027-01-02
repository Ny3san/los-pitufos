package dev.pitufos.client.modules.movement;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.modules.combat.KeyTaps;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;

/** Holds the sprint key for you. Vanilla still decides when sprinting is possible (hunger, sneaking, item use, walking forward). */
public final class ToggleSprint extends Module {
    private static ToggleSprint instance;

    private final ModeSetting mode = add(new ModeSetting("Mode", "Auto", "Auto", "Toggle", "Vanilla"));
    private final BoolSetting notInvisible = add(new BoolSetting("Not While Invisible", false)
        .desc("Lets go of sprint while you are invisible, so its particles do not show you."));
    private final KeybindSetting force = add(new KeybindSetting("Force Toggle", -1, this::flip));

    private boolean sprinting;

    private void flip() {
        if (!isEnabled() || !mode.is("Toggle")) return;
        sprinting = !sprinting;
        if (!sprinting && mc.player != null) mc.player.setSprinting(false);
    }

    public ToggleSprint() {
        super("Toggle Sprint", "Sprint automatically or tap the sprint key to toggle.", Category.MOVEMENT, "Ground");
        instance = this;
        notInvisible.visibleWhen(() -> !mode.is("Vanilla"));
        force.visibleWhen(() -> mode.is("Toggle"));
    }

    @Override public void onEnable() {
        // Discard presses from before the module was enabled.
        while (mc.options != null && mc.options.sprintKey.consumeClick()) {}
    }

    @Override public void onDisable() {
        if ((mode.is("Auto") || sprinting) && mc.player != null) mc.player.setSprinting(false);
        sprinting = false;
    }

    @Override public void onPreTick() {
        // A tap can start and end between ticks, the queued press still counts.
        while (mc.options.sprintKey.consumeClick()) if (mc.screen == null) flip();
        if (!mode.is("Toggle")) sprinting = false;
        // Without the key a sprint goes on until you stop walking.
        if (hidden() && mc.player.isSprinting()) mc.player.setSprinting(false);
    }

    private boolean hidden() { return !mode.is("Vanilla") && notInvisible.on() && mc.player != null && mc.player.isInvisible(); }

    /** What vanilla gets when it asks for the sprint key. */
    public static boolean held(boolean down) {
        if (KeyTaps.walks()) return false;
        ToggleSprint m = instance;
        if (m == null || !m.isEnabled() || mc.screen != null || m.mode.is("Vanilla")) return down;
        return (m.mode.is("Auto") || m.sprinting) && !m.hidden();
    }
}
