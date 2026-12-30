package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.BoolSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.Items;

/** One key: takes the fishing rod, casts it where the player looks and goes back to the sword. Leaving the slot also takes the line in. */
public final class RodMacro extends Combo {
    /** The hook starts at 1.5 blocks per tick and loses 8% of it in each. */
    private static final double SPEED = 1.5, DRAG = 0.92;
    /** Farther away the hook falls short of a player at the same height. */
    private static final double RANGE = 15, DEGREES = 15;
    private final BoolSetting smart, balls;
    public RodMacro() {
        super("RodMacro", "One key to cast your fishing rod and go back to your sword.", "Sword", true);
        addDelay(0, 0, "Random time between the key and the throw.");
        addSwapBack(250, 350);
        addExtras();
        smart = add(new BoolSetting("Smart Swap Back", false)
            .desc("Goes back as soon as the hook should have reached the player you aim at. Without one, after Swap Back Delay."));
        balls = add(new BoolSetting("Snowballs And Eggs", false).desc("Without a fishing rod in your hotbar, throws one of these."));
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        int slot = CombatRules.findInHotbar(p, Items.FISHING_ROD);
        boolean rod = slot != CombatRules.NO_SLOT;
        if (!rod && balls.on()) slot = CombatRules.findInHotbar(p, stack -> stack != null && (stack.getItem() == Items.SNOWBALL || stack.getItem() == Items.EGG));
        if (slot == CombatRules.NO_SLOT) {
            fail("no fishing rod in your hotbar");
            return;
        }
        swap.to(p, slot);
        CombatRules.useHeld(p);
        PlayerEntity target = rod && smart.on() ? CombatRules.aimed(p, RANGE, DEGREES) : null;
        if (target != null) backIn(flight(p.getEyePosition(1).distanceTo(CombatRules.center(target.getShape()))) + CombatRules.late(p));
        else if (!rod) backIn(1); // nothing hangs on the hand
    }

    /** Ticks until the hook has flown {@code blocks}. */
    static int flight(double blocks) {
        int ticks = 0;
        for (double speed = SPEED; blocks > 0 && ticks < 40; speed *= DRAG, ticks++) blocks -= speed;
        return ticks;
    }
}
