package dev.pitufos.client.modules.combat;

import com.mojang.blaze3d.platform.InputConstants;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;

/** Holds the player's clicks on opponents back while their hit would be wasted. Must run before the modules that take those clicks. */
public final class HitSelect extends Module {
    private static final int NOBODY = -1;
    /** Longest time a click is held back: a little more than the immunity after a hit. */
    private static final int WAIT = 12;

    { addBindMode(); }

    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only while you hold a sword, axe, mace or trident."));
    private final BoolSetting onlyOnGround = add(new BoolSetting("Only On Ground", true).desc("Holds the hit back until the opponent stands on the ground."));
    private final BoolSetting damageTick = add(new BoolSetting("Damage Tick", true)
        .desc("Holds the hit back while the opponent still takes no damage from the last one."));

    { addExtras(); }

    private final BoolSetting crits = add(new BoolSetting("Wait For Crits", false).desc("In a jump, holds the hit back until you fall."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of those clicks are held back."));
    private final BoolSetting misses = add(new BoolSetting("Skip Misses", false)
        .desc("Near an opponent, leaves out clicks into the air: each one empties your attack charge and blocks your clicks for 500 ms."));
    private final NumberSetting missRange = add(new NumberSetting("Miss Range", 6, 3, 12, 0.5).suffix(" blocks")
        .desc("How close an opponent has to be for that. Farther away your clicks stay as they are."));

    /** Id of the opponent the held back click was for, and the last tick in which it still counts. */
    private int waiting = NOBODY, until, tick;
    /** The last opponent hit: the client learns of that hit only after {@code blindUntil}. */
    private int struck = NOBODY, blindUntil;

    public HitSelect() {
        super("HitSelect", "Your clicks on a player wait until the hit counts.", Category.COMBAT, "Sword");
        missRange.visibleWhen(misses::on);
    }

    @Override public void onDisable() { waiting = NOBODY; }

    @Override
    public void onPreTick() {
        LocalPlayer p = mc.player;
        tick++;
        Player target = !AnchorMacro.canAct(p) || weaponOnly.on() && !CombatRules.weapon(p.getMainHandItem()) ? null : AutoShieldBreaker.crosshairPlayer(p);
        if (target == null || tick > until || target.getId() != waiting) waiting = NOBODY;
        if (target == null) {
            if (misses.on() && AnchorMacro.canAct(p) && (!weaponOnly.on() || CombatRules.weapon(p.getMainHandItem()))
                    && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.MISS && CombatRules.closest(p, missRange.dbl()) != null)
                while (mc.options.keyAttack.consumeClick()) {}
            return;
        }
        if (damageTick.on() && (target.getId() == struck && tick <= blindUntil || !CombatRules.vulnerable(p, target)) || onlyOnGround.on() && !target.onGround() || crits.on() && !CombatRules.critOrGround(p)) {
            if (!CombatRules.roll(chance)) return;
            while (mc.options.keyAttack.consumeClick()) {
                waiting = target.getId();
                until = tick + WAIT;
            }
        } else {
            boolean hits = waiting != NOBODY;
            while (mc.options.keyAttack.consumeClick()) hits = true;
            waiting = NOBODY;
            if (!hits) return;
            struck = target.getId();
            blindUntil = tick + CombatRules.late(p);
            // One click for all of them, and as a click, so the modules that swap for it still can.
            KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()));
        }
    }
}
