package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;

/** Taps a movement key after the player's own hits on players. */
abstract class HitTap extends Module {
    /** Vanilla gives the sprint knockback only above this charge. */
    private static final float SPRINT_CHARGE = 0.9f;
    /** Ticks after the last hit taken in which a fight still counts as a trade. */
    private static final int TRADE = 20;

    private final RangeSetting hold, reaction;
    private final NumberSetting chance;
    private final BoolSetting onlyVulnerable, onlyCharged, weaponOnly, trades;
    private int reactIn, tick, hurtAt = -TRADE;

    HitTap(String name, String description, String key, int holdLow, int holdHigh, boolean onlySprinting) {
        super(name, description, Category.COMBAT, "Sword");
        addBindMode();
        chance = add(CombatRules.chance().desc("How many of your hits start it."));
        hold = add(new RangeSetting("Hold Length", holdLow, holdHigh, 50, 500).suffix(" ms")
            .desc(key + " for a random time in this range."));
        reaction = add(CombatRules.ms("Reaction", 10, 30, 500)
            .desc("Random time after the hit before it starts."));
        addExtras();
        onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
            .desc("Skips hits that deal no damage because the last one was too recent."));
        onlyCharged = add(new BoolSetting("Only Charged", false)
            .desc("Skips hits below 90% attack charge: Minecraft gives them no sprint knockback to reset."));
        weaponOnly = add(new BoolSetting("Weapon Only", false).desc("Only with a sword, axe, mace or trident in hand."));
        trades = add(new BoolSetting("Only In Trades", false)
            .desc("Only while you were hit yourself in the last second. In a combo you keep walking."));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (isEnabled() && player == mc.player && entity instanceof Player target && (!onlySprinting || player.isSprinting())
                    && (!onlyCharged.on() || player.getAttackStrengthScale(0.5f) > SPRINT_CHARGE)
                    && (!weaponOnly.on() || CombatRules.weapon(player.getMainHandItem())) && (!trades.on() || tick - hurtAt < TRADE)
                    && (!onlyVulnerable.on() || CombatRules.vulnerable(mc.player, target)) && CombatRules.roll(chance)) {
                reactIn = CombatRules.ticks(reaction);
                if (reactIn == 0) tap(CombatRules.ticks(hold));
            }
            return InteractionResult.PASS;
        });
    }

    /** Taps the key for this many ticks; 0 lets go of it. */
    abstract void tap(int ticks);

    @Override
    public void onPreTick() {
        tick++;
        if (mc.player != null && mc.player.hurtTime > 0) hurtAt = tick;
        if (reactIn > 0 && --reactIn == 0) tap(CombatRules.ticks(hold));
    }

    @Override
    public void onDisable() {
        reactIn = 0;
        tap(0);
    }
}
