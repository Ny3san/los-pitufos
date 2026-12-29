package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.ModeSetting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;

/**
 * A hotbar swap that can be undone, unless the player picked another slot meanwhile. The way back never goes out in the
 * tick of a click: the server still counts that click as running until the tick ends (Grim: PacketOrderE).
 */
public final class SlotSwap {
    private static final List<SlotSwap> RESTORES = new ArrayList<>();
    private int before = -1, used;
    /** Goes back by itself at the start of the next tick. */
    private boolean pendingRestore;

    /** First thing in a tick: the clicks of the last one are over, so the slots that waited for that go back. */
    public static void tick(LocalPlayer p) {
        CombatRules.clicked = false;
        if (RESTORES.isEmpty()) return;
        List<SlotSwap> due = List.copyOf(RESTORES);
        RESTORES.clear();
        for (SlotSwap swap : due) if (swap.pendingRestore) {
            swap.pendingRestore = false;
            if (p == null) swap.forget(); else swap.back(p);
        }
    }

    void to(LocalPlayer p, int slot) {
        pendingRestore = false;
        int now = p.getInventory().getSelectedSlot();
        if (now == slot) return;
        if (before == -1) before = now;
        used = slot;
        p.getInventory().setSelectedSlot(slot);
    }

    static final String NONE = "None", SILENT = "Silent";

    /** The row for how a module gets its item in hand. */
    static ModeSetting mode(String name, String normal) {
        return new ModeSetting(name, NONE, NONE, normal, SILENT)
            .desc("None: only with the item already in your hand. " + normal + ": switches your hotbar slot. Silent: switches there, and back right after the click.");
    }

    /** Selects {@code slot} the way {@code mode} says; false when the player has to hold the item and does not. */
    boolean to(LocalPlayer p, int slot, ModeSetting mode) {
        if (mode.is(NONE)) return p.getInventory().getSelectedSlot() == slot;
        to(p, slot);
        return true;
    }

    boolean pending() { return before != -1; }

    /** The player left the slot this swap selected. */
    boolean stolen(LocalPlayer p) { return pending() && !OverTotem.refilling() && p.getInventory().getSelectedSlot() != used; }

    void back(LocalPlayer p) {
        if (!pending()) return;
        if (!CombatRules.canSwitchSlot() || OverTotem.refilling()) {
            if (!pendingRestore) RESTORES.add(this);
            pendingRestore = true;
            return;
        }
        if (!stolen(p)) p.getInventory().setSelectedSlot(before);
        forget();
    }

    void forget() {
        before = -1;
        pendingRestore = false;
    }
}
