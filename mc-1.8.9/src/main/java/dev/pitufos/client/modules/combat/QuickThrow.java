package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.KeybindSetting;
import dev.pitufos.client.setting.ModeSetting;
import java.util.function.Predicate;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** One key per item: swaps to it, throws it where the player looks and goes back. */
public final class QuickThrow extends Combo {
    /** A key pressed while another sequence runs still counts for this many ticks. */
    private static final int LATE_TICKS = 4;

    private final ModeSetting mode = new ModeSetting("Mode", "Normal", "Normal", SlotSwap.SILENT)
        .desc("Normal: switches your hotbar slot. Silent: switches there, and back right after the click.");
    /** What the pressed key throws; null when no key waits. */
    private Predicate<ItemStack> wanted;
    private String missing;
    private int wait;

    public QuickThrow() {
        super("QuickThrow", "One key each to throw an ender pearl or a splash potion from your hotbar.", "Nether Pot", false);
        key("Pearl Key", "Throws an ender pearl.", "ender pearl", stack -> stack != null && stack.getItem() == Items.ENDER_PEARL);
        add(mode);
        addDelay(10, 30, "Random time between the key and the throw.");
        addExtras();
        key("Potion Key", "Throws a splash potion, whatever its effect.", "splash potion", stack -> AutoPot.splash(stack, null));
        addSwapBack(0, 0);
    }

    private void key(String name, String description, String item, Predicate<ItemStack> fits) {
        add(new KeybindSetting(name, -1, () -> {
            if (!isEnabled()) return;
            wanted = fits;
            missing = item;
            wait = CombatRules.ticks(delay);
        })).desc(description);
    }

    @Override
    public void onPreTick() {
        if (wanted != null && (!ready(mc.player) || --wait < -LATE_TICKS)) wanted = null;
        super.onPreTick();
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        if (wanted == null || wait >= 0) return;
        int slot = CombatRules.findInHotbar(p, wanted);
        wanted = null;
        if (slot == CombatRules.NO_SLOT) {
            fail("no " + missing + " in your hotbar");
            return;
        }
        swap.to(p, slot);
        CombatRules.useHeld(p);
        if (mode.is(SlotSwap.SILENT)) swap.back(p);
    }
}
