package dev.pitufos.client.modules.combat;

import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.Items;

/** One key: takes the fishing rod, casts it where the player looks and goes back to the sword. Leaving the slot also takes the line in. */
public final class RodMacro extends Combo {
    public RodMacro() {
        super("RodMacro", "One key to cast your fishing rod and go back to your sword.", "Sword", true);
        addDelay(0, 0, "Random time between the key and the throw.");
        addSwapBack(250, 350);
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        int slot = CombatRules.findInHotbar(p, Items.FISHING_ROD);
        if (slot == CombatRules.NO_SLOT) {
            fail("no fishing rod in your hotbar");
            return;
        }
        swap.to(p, slot);
        CombatRules.useHeld(p);
    }
}
