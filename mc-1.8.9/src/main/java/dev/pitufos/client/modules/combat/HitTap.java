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
    private final RangeSetting hold, reaction;
    private final NumberSetting chance;
    private final BoolSetting onlyVulnerable;
    private final boolean onlySprinting;
    private int reactIn;

    HitTap(String name, String description, String key, boolean onlySprinting) {
        super(name, description, Category.COMBAT, "Sword");
        this.onlySprinting = onlySprinting;
        addBindMode();
        chance = add(CombatRules.chance().desc("How many of your hits start it."));
        hold = add(new RangeSetting("Hold Length", 100, 200, 50, 500).suffix(" ms").desc(key + " for a random time in this range."));
        reaction = add(CombatRules.ms("Reaction", 10, 30, 500).desc("Random time after the hit before it starts."));
        addExtras();
        onlyVulnerable = add(new BoolSetting("Only Vulnerable", true).desc("Skips hits that deal no damage because the last one was too recent."));
    }

    /** Taps the key for this many ticks; 0 lets go of it. */
    abstract void tap(int ticks);

    @Override
    public void onAttack(Entity entity) {
        if (!(entity instanceof PlayerEntity target) || onlySprinting && !mc.player.isSprinting()
            || onlyVulnerable.on() && !CombatRules.vulnerable(mc.player, target) || !CombatRules.roll(chance)) return;
        reactIn = CombatRules.ticks(reaction);
        if (reactIn == 0) tap(CombatRules.ticks(hold));
    }

    @Override public void onPreTick() { if (reactIn > 0 && --reactIn == 0) tap(CombatRules.ticks(hold)); }

    @Override
    public void onDisable() {
        reactIn = 0;
        tap(0);
    }
}
