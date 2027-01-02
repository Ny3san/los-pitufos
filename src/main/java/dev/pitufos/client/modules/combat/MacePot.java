package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;

/** Throws strength and speed at the player's feet when they run out, from the hotbar or straight from the inventory. */
public final class MacePot extends Combo {
    private static final List<Holder<MobEffect>> EFFECTS = List.of(MobEffects.STRENGTH, MobEffects.SPEED);

    {
        addBindMode();
        addDelay(300, 300, "Random time between two potions.");
    }

    private final BoolSetting autoDisable = add(new BoolSetting("Auto Disable", false).desc("Switches the module off once you have both effects."));
    private final NumberSetting pitch = add(AutoPot.pitch());

    { addExtras(); }

    private final BoolSetting fromInventory = add(new BoolSetting("From Inventory", true)
        .desc("Without the potion in your hotbar, takes it from your inventory for the throw."));
    private final BoolSetting moving = add(Borrow.whileMoving());

    private final Borrow borrow = new Borrow();
    private boolean inHand;
    /** What the potion from the inventory does. */
    private Holder<MobEffect> borrowed;
    private int tick, restUntil;
    /** Per effect: the tick by which a thrown potion has to have worked. */
    private final int[] landsAt = new int[EFFECTS.size()];

    public MacePot() {
        super("MacePot", "Throws strength and speed potions at your feet when you have a mace and the effect ran out.", "Nether Pot", false);
        moving.visibleWhen(fromInventory::on);
        addSwapBack();
    }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        tick++;
        if (p == null) borrow.forget();
        else if (borrow.pending() && !inHand && AnchorMacro.canAct(p)) {
            borrow.back(p, moving.on()); // the tick after the throw
            return;
        }
        super.onPreTick();
    }

    @Override
    void watch(LocalPlayer p) {
        if (tick < restUntil) return;
        if (autoDisable.on() && EFFECTS.stream().allMatch(p::hasEffect)) {
            setEnabled(false);
            return;
        }
        if (AnchorMacro.findInHotbar(p, Items.MACE) == AnchorMacro.NO_SLOT || AutoPot.tooHigh(p)) return;
        for (Holder<MobEffect> effect : EFFECTS) {
            if (p.hasEffect(effect) || tick < landsAt[EFFECTS.indexOf(effect)]) continue;
            int slot = CombatRules.find(p, 0, 9, stack -> AutoPot.splash(stack, effect));
            if (slot != AnchorMacro.NO_SLOT) {
                pot(p, slot, effect);
                return;
            }
            int stored = fromInventory.on() ? CombatRules.find(p, 9, 36, stack -> AutoPot.splash(stack, effect)) : AnchorMacro.NO_SLOT;
            if (stored == AnchorMacro.NO_SLOT || !borrow.take(p, stored, moving.on())) continue;
            inHand = true;
            borrowed = effect;
            begin(2);
            return;
        }
    }

    @Override
    void step(LocalPlayer p) {
        if (pot(p, p.getInventory().getSelectedSlot(), borrowed)) end("thrown");
    }

    private boolean pot(LocalPlayer p, int slot, Holder<MobEffect> effect) {
        if (!AutoPot.throwDown(p, swap, slot, pitch.flt())) return false;
        restUntil = tick + CombatRules.ticks(delay);
        landsAt[EFFECTS.indexOf(effect)] = tick + AutoPot.LAND_TICKS;
        return true;
    }

    @Override void stopped() { inHand = false; }

    @Override
    public void onDisable() {
        super.onDisable();
        if (mc.player != null) borrow.back(mc.player, moving.on());
        borrow.forget(); // when no click was allowed
    }
}
