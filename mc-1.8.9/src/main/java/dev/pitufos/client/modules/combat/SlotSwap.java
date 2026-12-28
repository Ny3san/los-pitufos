package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.ModeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;

/** A hotbar swap that can be undone, unless the player picked another slot meanwhile. */
final class SlotSwap {
    static final String NONE = "None", SILENT = "Silent";
    private int before = -1, used;

    /** The row for how a module gets its item in hand. */
    static ModeSetting mode(String name, String normal) { return mode(name, normal, NONE); }

    static ModeSetting mode(String name, String normal, String start) {
        return new ModeSetting(name, start, NONE, normal, SILENT)
            .desc("None: only with the item already in your hand. " + normal + ": switches your hotbar slot. Silent: switches there and back within one click.");
    }

    void to(LocalClientPlayerEntity p, int slot) {
        int now = p.inventory.selectedSlot;
        if (now == slot) return;
        if (before == -1) before = now;
        used = slot;
        p.inventory.selectedSlot = slot;
    }

    /** Selects {@code slot} the way {@code mode} says; false when the player has to hold the item and does not. */
    boolean to(LocalClientPlayerEntity p, int slot, ModeSetting mode) {
        if (mode.is(NONE)) return p.inventory.selectedSlot == slot;
        to(p, slot);
        return true;
    }

    boolean pending() { return before != -1; }

    /** The player left the slot this swap selected. */
    boolean stolen(LocalClientPlayerEntity p) { return pending() && p.inventory.selectedSlot != used; }

    void back(LocalClientPlayerEntity p) {
        if (pending() && !stolen(p)) p.inventory.selectedSlot = before;
        forget();
    }

    void forget() { before = -1; }
}
