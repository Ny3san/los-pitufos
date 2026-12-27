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

    /** Id of the opponent the held back click was for, and the last tick in which it still counts. */
    private int waiting = NOBODY, until, tick;
    /** The last opponent hit: the client learns of that hit only after {@code blindUntil}. */
    private int struck = NOBODY, blindUntil;

    public HitSelect() { super("HitSelect", "Your clicks on a player wait until the hit counts.", Category.COMBAT, "Sword"); }

    @Override public void onDisable() { waiting = NOBODY; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        PlayerEntity target = !CombatRules.canAct(p) || weaponOnly.on() && !CombatRules.weapon(p.getItemInHand()) ? null : CombatRules.crosshairPlayer(p);
        if (target == null || tick > until || target.getNetworkId() != waiting) waiting = NOBODY;
        if (target == null) return;
        if (damageTick.on() && (target.getNetworkId() == struck && tick <= blindUntil || !CombatRules.vulnerable(p, target))
                || onlyOnGround.on() && !target.onGround || crits.on() && !CombatRules.critOrGround(p)) {
            if (!CombatRules.roll(chance)) return;
            while (mc.options.attackKey.consumeClick()) {
                waiting = target.getNetworkId();
                until = tick + WAIT;
            }
        } else {
            boolean hits = waiting != NOBODY;
            while (mc.options.attackKey.consumeClick()) hits = true;
            waiting = NOBODY;
            if (!hits) return;
            struck = target.getNetworkId();
            blindUntil = tick + CombatRules.late(p);
            // One click for all of them, and as a click, so the modules that swap for it still can.
            ((KeyBindingAccessor) mc.options.attackKey).pitufos$clicks(1);
        }
    }
}
