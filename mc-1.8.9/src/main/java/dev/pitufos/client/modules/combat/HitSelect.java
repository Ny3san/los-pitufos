package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.KeyBindingAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.player.PlayerEntity;

/** Holds the player's clicks on opponents back while their hit would be wasted. Must run before the modules that take those clicks. */
public final class HitSelect extends Module {
    private static final int NOBODY = -1;
    /** Longest time a click is held back: a little more than the immunity after a hit. */
    private static final int WAIT = 12;

    { addBindMode(); }
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only while you hold a sword or axe."));
    private final BoolSetting onlyOnGround = add(new BoolSetting("Only On Ground", true).desc("Holds the hit back until the opponent stands on the ground."));
    private final BoolSetting damageTick = add(new BoolSetting("Damage Tick", true)
        .desc("Holds the hit back while the opponent still takes no damage from the last one."));
    { addExtras(); }
    private final BoolSetting crits = add(new BoolSetting("Wait For Crits", false).desc("In a jump, holds the hit back until you fall."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of those clicks are held back."));

    private final NumberSetting opening = add(new NumberSetting("First Hit Wait", 0, 0, 1000, 50).whole().suffix(" ms")
        .desc("At the start of a fight, holds your click back until the opponent hits you or this time is over: who hits second starts the combo. 0: off."));
    private final NumberSetting rest = add(new NumberSetting("Hit Pause", 0, 0, 1000, 50).whole().suffix(" ms")
        .desc("Shortest time between two of your hits on the same opponent. 0: off."));
    private final NumberSetting trade = add(new NumberSetting("Trade Wait", 0, 0, 500, 50).whole().suffix(" ms")
        .desc("Waits this much longer while you are being hit yourself, so your hit lands after theirs. 0: off."));
    private final BoolSetting sprinting = add(new BoolSetting("Only Sprinting", false).desc("Holds clicks back only while you sprint."));
    private final BoolSetting swing = add(new BoolSetting("Swing Anyway", false).desc("Your arm still swings for a click that is held back."));

    /** Ticks without a hit from either side after which a fight starts anew. */
    private static final int PEACE = 60;

    /** Id of the opponent the held back click was for, and the last tick in which it still counts. */
    private int waiting = NOBODY, until, tick;
    /** The last opponent hit: the client learns of that hit only after {@code blindUntil}. */
    private int struck = NOBODY, blindUntil, struckAt;
    /** Last tick with a hit in either direction, and the tick of the first click held back for {@link #opening}. */
    private int foughtAt = -PEACE - 1, openedAt;

    public HitSelect() { super("HitSelect", "Your clicks on a player wait until the hit counts.", Category.COMBAT, "Sword"); }

    @Override
    public void onDisable() {
        waiting = NOBODY;
        foughtAt = tick - PEACE - 1;
    }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        if (p != null && p.damagedTimer > 0) foughtAt = tick;
        PlayerEntity target = !CombatRules.canAct(p) || weaponOnly.on() && !CombatRules.weapon(p.getItemInHand()) || sprinting.on() && !p.isSprinting() ? null : CombatRules.crosshairPlayer(p);
        if (target == null || tick > until || target.getNetworkId() != waiting) waiting = NOBODY;
        if (target == null) return;
        int patience = CombatRules.ticks(opening);
        boolean first = patience > 0 && tick - foughtAt > PEACE && (waiting == NOBODY || tick - openedAt < patience);
        int pause = CombatRules.ticks(rest) + (p.damagedTimer > 0 ? CombatRules.ticks(trade) : 0);
        if (first || target.getNetworkId() == struck && tick - struckAt < pause || damageTick.on() && (target.getNetworkId() == struck && tick <= blindUntil || !CombatRules.vulnerable(p, target))
                || onlyOnGround.on() && !target.onGround || crits.on() && !CombatRules.critOrGround(p)) {
            if (!CombatRules.roll(chance)) return;
            if (swing.on() && mc.options.attackKey.isPressed() && waiting == NOBODY) p.swingArm();
            while (mc.options.attackKey.consumeClick()) {
                if (waiting == NOBODY) openedAt = tick;
                waiting = target.getNetworkId();
                until = (first ? openedAt + patience : tick) + WAIT + pause;
            }
        } else {
            boolean hits = waiting != NOBODY;
            while (mc.options.attackKey.consumeClick()) hits = true;
            waiting = NOBODY;
            if (!hits) return;
            struck = target.getNetworkId();
            foughtAt = struckAt = tick;
            blindUntil = tick + CombatRules.late(p);
            // One click for all of them, and as a click, so the modules that swap for it still can.
            ((KeyBindingAccessor) mc.options.attackKey).pitufos$clicks(1);
        }
    }
}
