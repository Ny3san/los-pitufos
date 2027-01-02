package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.player.PlayerEntity;

/** Taps a movement key after the player's own hits on players. */
abstract class HitTap extends Module {
    /** Ticks after the last hit taken in which a fight still counts as a trade. */
    private static final int TRADE = 20;

    private final RangeSetting hold, reaction;
    private final NumberSetting chance;
    private final BoolSetting onlyVulnerable, weaponOnly, trades;
    private final boolean onlySprinting;
    private int reactIn, tick, hurtAt = -TRADE;

    HitTap(String name, String description, String key, boolean onlySprinting) {
        super(name, description, Category.COMBAT, "Sword");
        this.onlySprinting = onlySprinting;
        addBindMode();
        chance = add(CombatRules.chance().desc("How many of your hits start it."));
        hold = add(new RangeSetting("Hold Length", 100, 200, 50, 500).suffix(" ms").desc(key + " for a random time in this range."));
        reaction = add(CombatRules.ms("Reaction", 10, 30, 500).desc("Random time after the hit before it starts."));
        addExtras();
        onlyVulnerable = add(new BoolSetting("Only Vulnerable", true).desc("Skips hits that deal no damage because the last one was too recent."));
        weaponOnly = new BoolSetting("Weapon Only", false).desc("Only with a sword or axe in hand.");
        if (!(this instanceof BlockHit)) add(weaponOnly); // that one needs a sword anyway
        trades = add(new BoolSetting("Only In Trades", false)
            .desc("Only while you were hit yourself in the last second. In a combo you keep walking."));
    }

    /** The player's hits start it. */
    boolean afterHits() { return true; }

    /** Hit in the last second, if Only In Trades asks for that. */
    final boolean traded() { return !trades.on() || tick - hurtAt < TRADE; }

    final int holdTicks() { return CombatRules.ticks(hold); }

    final boolean rolled() { return CombatRules.roll(chance); }

    /** Taps the key for this many ticks; 0 lets go of it. */
    abstract void tap(int ticks);

    @Override
    public void onAttack(Entity entity) {
        if (!(entity instanceof PlayerEntity target) || !afterHits() || onlySprinting && !mc.player.isSprinting()
            || weaponOnly.on() && !CombatRules.weapon(mc.player.getItemInHand()) || !traded()
            || onlyVulnerable.on() && !CombatRules.vulnerable(mc.player, target) || !CombatRules.roll(chance)) return;
        reactIn = CombatRules.ticks(reaction);
        if (reactIn == 0) tap(CombatRules.ticks(hold));
    }

    @Override
    public void onPreTick() {
        tick++;
        if (mc.player != null && mc.player.damagedTimer > 0) hurtAt = tick;
        if (reactIn > 0 && --reactIn == 0) tap(CombatRules.ticks(hold));
    }

    @Override
    public void onDisable() {
        reactIn = 0;
        tap(0);
    }
}
