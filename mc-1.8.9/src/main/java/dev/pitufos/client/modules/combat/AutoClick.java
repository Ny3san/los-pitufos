package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.KeyBindingAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.world.HitResult;

/** Presses the attack key again and again while the player holds it. Runs before {@link HitSelect}, which may hold such a click back. */
public final class AutoClick extends Module {
    { addBindMode(); }
    private final ModeSetting style = add(CombatRules.style("Legit: the speed drifts and drops for a moment now and then, like a hand. Blatant: always inside your CPS."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of the clicks are made."));
    private final RangeSetting cps = add(new RangeSetting("CPS", 9, 13, 1, 20).desc("Clicks per second, a new random value for each click. The game takes one click per tick, so 20 at most."));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only with a sword or axe in hand."));
    private final BoolSetting breakBlocks = add(new BoolSetting("Break Blocks", true).desc("Does not click while you look at a block, so you can still break it."));

    /** One click in this many comes late. */
    private static final int DROP = 20;
    /** Slow drift of the speed, 1 is the CPS of the row. */
    private double pace = 1;
    /** Ticks until the next click, with fractions: 13 clicks per second are not a whole number of ticks. */
    private double wait;

    public AutoClick() { super("AutoClick", "Clicks for you while you hold the attack button.", Category.COMBAT, "Sword"); }

    @Override public void onDisable() { wait = 0; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (!CombatRules.playing(p) || !mc.options.attackKey.isPressed() || weaponOnly.on() && !CombatRules.weapon(p.getItemInHand())) {
            wait = 1; // the press itself is a click
            return;
        }
        if (wait > 0) wait--;
        if (wait > 0 || !CombatRules.canAct(p)) return;
        if (breakBlocks.on() && mc.crosshairTarget != null && mc.crosshairTarget.type == HitResult.Type.BLOCK) return;
        if (CombatRules.roll(chance)) ((KeyBindingAccessor) mc.options.attackKey).pitufos$clicks(1);
        wait += 20.0 / cps.roll();
        if (!style.is(CombatRules.LEGIT)) return;
        var random = ThreadLocalRandom.current();
        pace = Math.clamp(pace + random.nextGaussian() * 0.05, 0.85, 1.15);
        wait *= random.nextInt(DROP) == 0 ? 2 * pace : pace;
    }
}
