package dev.pitufos.client.modules.combat;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;

/**
 * A short sequence of swaps and clicks. Only one runs at a time. It ends by itself after its tick limit, and when the
 * player opens a screen, dies, leaves the world or picks another slot; the swap back is never in the tick of a click.
 */
abstract class Combo extends Module {
    private static Combo running;
    /** For the subclass to {@code add}: time from the bind to the action. */
    RangeSetting delay = CombatRules.ms("Delay", 0, 0, 500);
    private BoolSetting swapBack = new BoolSetting("Swap Back", true);
    private RangeSetting swapBackDelay = CombatRules.ms("Swap Back Delay", 0, 0, 500);
    final SlotSwap swap = new SlotSwap();
    /** The bind runs the sequence once instead of switching the module on and off. */
    private final boolean keyed;
    private int tick, ticksLeft;
    /** Ticks when the pressed bind acts and when the slot goes back; -1 when none is due. */
    private int actAt = -1, backAt = -1;

    Combo(String name, String description, String group, boolean keyed) {
        super(name, description, Category.COMBAT, group);
        this.keyed = keyed;
        delay.desc("Random time between the key and the action.");
    }

    /** Adds the rows of a module that swaps, at this place of its list. */
    final void addSwapBack(int low, int high) {
        swapBack = add(new BoolSetting("Swap Back", true).desc("Returns to the previous slot afterwards."));
        swapBackDelay = add(CombatRules.ms("Swap Back Delay", low, high, 500));
        swapBackDelay.desc("Random time before the slot goes back.").visibleWhen(swapBack::on);
    }

    final void addDelay(int low, int high, String description) { delay = add(CombatRules.ms("Delay", low, high, 500).desc(description)); }

    /** Some sequence is running; the other combat modules wait for it. */
    static boolean busy() { return running != null; }

    /** Every tick while nothing runs, or once per press of the bind, and again while it turns the head: {@link #begin} when it is time. */
    abstract void watch(LocalClientPlayerEntity p);

    /** Every tick of the running sequence, from the one after {@link #begin}. */
    void step(LocalClientPlayerEntity p) {}

    /** The sequence is over, for whatever reason. */
    void stopped() {}

    /** The player can go on with the sequence. */
    boolean ready(LocalClientPlayerEntity p) { return CombatRules.playing(p) && !p.hasItemInUse(); }

    final void begin(int ticks) {
        running = this;
        ticksLeft = ticks;
        PitufosClient.LOGGER.debug("{}: started", name);
    }

    final void end(String reason) {
        if (running != this) return;
        running = null;
        PitufosClient.LOGGER.debug("{}: ended, {}", name, reason);
        stopped();
    }

    /** Tells the player why nothing (more) happens. */
    final void fail(String reason) {
        mc.gui.setOverlayMessage(displayName + ": " + reason, false);
        end(reason);
    }

    boolean keyed() { return keyed; }

    @Override
    public void onKeybind() {
        if (!keyed()) {
            super.onKeybind();
            return;
        }
        setEnabled(true);
        if (actAt < 0) actAt = tick + 1 + CombatRules.ticks(delay);
    }

    @Override
    public void onDisable() {
        end("disabled");
        actAt = -1;
        if (mc.player != null) putBack(mc.player); else swap.forget();
    }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        if (!ready(p)) actAt = -1; // no late action after a screen closes
        if (p == null || mc.world == null) {
            end("left the world");
            swap.forget();
        } else if (!CombatRules.canSwitchSlot()) {
            // another module clicked in this tick: the next one goes on
        } else if (running == this) {
            if (!ready(p)) end("interrupted");
            else if (swap.stolen(p)) end("another slot was picked");
            else if (ticksLeft-- <= 0) end("timed out");
            else {
                Rotations.turning = false;
                step(p);
                if (Rotations.turning) ticksLeft++; // the time the head needs does not count
            }
        } else if (!busy() && ready(p) && (keyed() ? actAt >= 0 && tick >= actAt : !swap.pending())) {
            // A new press goes first; the slot to go back to stays the same.
            actAt = backAt = -1;
            if (swap.stolen(p)) swap.forget();
            Rotations.turning = false;
            watch(p);
            if (keyed() && Rotations.turning && running != this) actAt = tick + 1; // again, until the head is there
        } else if (swap.pending()) {
            if (backAt < 0) backAt = tick + CombatRules.ticks(swapBackDelay);
            if (tick >= backAt) putBack(p);
        }
    }

    /** The slot goes back in this many ticks, whatever Swap Back Delay says. */
    final void backIn(int ticks) { backAt = tick + ticks; }

    private void putBack(LocalClientPlayerEntity p) {
        backAt = -1;
        if (swapBack.on()) swap.back(p); else swap.forget();
    }
}
