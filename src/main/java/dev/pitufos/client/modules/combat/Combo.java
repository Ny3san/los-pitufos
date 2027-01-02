package dev.pitufos.client.modules.combat;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * A short sequence of swaps and clicks. Only one runs at a time. It ends by itself after its tick limit, and when the
 * player opens a screen, dies, leaves the world or picks another slot; the swap back is never in the tick of a click.
 */
abstract class Combo extends Module {
    private static Combo running;

    /** For the subclass to {@code add}: time from the bind to the action. */
    RangeSetting delay = CombatRules.ms("Delay", 0, 500);
    private BoolSetting swapBack = new BoolSetting("Swap Back", true);
    private RangeSetting swapBackDelay = CombatRules.ms("Swap Back Delay", 0, 500);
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
    final void addSwapBack() { addSwapBack(0, 0); }

    final void addSwapBack(int low, int high) { addSwapBack("Swap Back", "Swap Back Delay", low, high); }

    final void addSwapBack(String name, String delayName, int low, int high) {
        swapBack = add(new BoolSetting(name, true).desc("Returns to the previous slot afterwards."));
        swapBackDelay = add(CombatRules.ms(delayName, low, high, 500));
        swapBackDelay.desc("Random time before the slot goes back.").visibleWhen(swapBack::on);
    }

    final void addDelay(int low, int high, String description) { delay = add(CombatRules.ms("Delay", low, high, 500).desc(description)); }

    /** Some sequence is running, or a totem moves to the offhand; the other combat modules wait for it. */
    static boolean busy() { return running != null || OverTotem.refilling(); }

    /** Every tick while nothing runs, or once per press of the bind, and again while it turns the head: {@link #begin} when it is time. */
    abstract void watch(LocalPlayer p);

    /** Every tick of the running sequence, from the one after {@link #begin}. */
    abstract void step(LocalPlayer p);

    /** The sequence is over, for whatever reason. */
    void stopped() {}

    /** The player can go on with the sequence. */
    boolean ready(LocalPlayer p) { return AnchorMacro.playing(p) && !p.isUsingItem(); }

    final void begin(int ticks) {
        running = this;
        ticksLeft = ticks;
        PitufosClient.LOGGER.debug("{}: started", name);
    }

    final void state(String state, int ticks) {
        ticksLeft = ticks;
        PitufosClient.LOGGER.debug("{}: {}", name, state);
    }

    final void end(String reason) {
        if (running != this) return;
        running = null;
        PitufosClient.LOGGER.debug("{}: ended, {}", name, reason);
        stopped();
    }

    /** Tells the player why nothing (more) happens. */
    final void fail(String reason) {
        PitufosClient.LOGGER.debug("{}: failed, {}", name, reason);
        if (mc.player != null) mc.player.sendOverlayMessage(Component.literal(displayName + ": " + reason));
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
        LocalPlayer p = mc.player;
        tick++;
        if (!ready(p)) actAt = -1; // no late action after a screen closes
        if (p == null || mc.level == null) {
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
        } else returnSlot(p);
    }

    /** Call every tick from the one after the swap: puts the slot back once Swap Back Delay is over. */
    final void returnSlot(LocalPlayer p) {
        if (!swap.pending()) return;
        if (backAt < 0) backAt = tick + CombatRules.ticks(swapBackDelay);
        if (tick >= backAt) putBack(p);
    }

    private void putBack(LocalPlayer p) {
        backAt = -1;
        if (swapBack.on()) swap.back(p); else swap.forget();
    }
}
