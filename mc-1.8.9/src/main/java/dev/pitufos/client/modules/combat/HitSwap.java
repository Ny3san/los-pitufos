package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.ClientPlayerInteractionManagerAccessor;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.SwordItem;

/** Swaps to the sword for the player's own click on another player. */
public final class HitSwap extends Combo {
    { addBindMode(); }
    private final RangeSetting swordDelay = add(CombatRules.ms("Swap Delay", 50, 50, 500).desc("Random time between the swap to the sword and its hit. 0 deals only the damage of the item from before."));
    { addSwapBack(50, 50); }

    private PlayerEntity target;
    /** Ticks until the hit. */
    private int wait;

    public HitSwap() { super("HitSwap", "Without a weapon in your hand, your click on a player hits with the sword in your hotbar.", "Sword", false); }

    @Override
    void watch(LocalClientPlayerEntity p) {
        PlayerEntity other = CombatRules.weapon(p.getItemInHand()) ? null : CombatRules.crosshairPlayer(p);
        int slot = other == null ? CombatRules.NO_SLOT : CombatRules.find(p, 0, 9, stack -> stack != null && stack.getItem() instanceof SwordItem);
        if (slot == CombatRules.NO_SLOT || !mc.options.attackKey.consumeClick()) return;
        swap.to(p, slot);
        // The server gives the hit the damage of the item it saw in hand a tick before.
        ((ClientPlayerInteractionManagerAccessor) mc.interactionManager).pitufos$sendSlot();
        wait = CombatRules.ticks(swordDelay);
        if (wait == 0) {
            CombatRules.hit(p, other);
            return;
        }
        target = other;
        begin(wait + 1);
    }

    @Override
    void step(LocalClientPlayerEntity p) {
        if (--wait > 0) return;
        if (CombatRules.crosshairPlayer(p) == target) CombatRules.hit(p, target);
        end("sword hit over");
    }

    @Override void stopped() { target = null; }
}
