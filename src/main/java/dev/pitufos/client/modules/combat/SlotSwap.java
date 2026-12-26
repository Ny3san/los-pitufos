package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.ModeSetting;
import net.minecraft.client.player.LocalPlayer;

/** A hotbar swap that can be undone, unless the player picked another slot meanwhile. */
final class SlotSwap {
    private int before = -1, used;

    void to(LocalPlayer p, int slot) {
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
            .desc("None: only with the item already in your hand. " + normal + ": switches your hotbar slot. Silent: switches there and back within one click.");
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
        if (OverTotem.refilling()) return; // the totem borrows the slot: the next tick goes back
        if (pending() && !stolen(p)) p.getInventory().setSelectedSlot(before);
        forget();
    }

    void forget() { before = -1; }
}
