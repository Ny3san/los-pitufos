package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.entity.living.effect.StatusEffect;

/** Fills the empty hotbar slots with splash potions while the player has the inventory open. */
public final class AutoPotRefill extends Module {
    /** {@code clickSlot} mode of a number key over a slot. */
    private static final int SWAP = 2;

    { addBindMode(); }
    private final BoolSetting onlyHealing = add(new BoolSetting("Health Pot Only", true).desc("Leaves other splash potions where they are."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 30, 50, 500).desc("Random time before each potion."));

    { addExtras(); }
    private final BoolSetting soups = add(new BoolSetting("Soups Too", false).desc("Also fills the slots with mushroom and rabbit stew."));
    private int tick, refillAt = -1;

    public AutoPotRefill() { super("AutoPotRefill", "Fills your empty hotbar slots with splash potions while your inventory is open.", Category.COMBAT, "Nether Pot"); }

    @Override public void onDisable() { refillAt = -1; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        tick++;
        int empty = CombatRules.NO_SLOT, stored = CombatRules.NO_SLOT;
        if (p != null && p.isAlive() && mc.screen instanceof SurvivalInventoryScreen && p.inventory.getCursorItem() == null) {
            empty = CombatRules.find(p, 0, 9, stack -> stack == null);
            stored = CombatRules.find(p, 9, 36, stack -> soups.on() && AutoSoup.soup(stack) || AutoPot.splash(stack, onlyHealing.on() ? StatusEffect.INSTANT_HEALTH : null));
        }
        if (empty == CombatRules.NO_SLOT || stored == CombatRules.NO_SLOT) {
            refillAt = -1;
            return;
        }
        if (refillAt < 0) refillAt = tick + CombatRules.ticks(delay);
        if (tick < refillAt) return;
        refillAt = -1;
        mc.interactionManager.clickSlot(p.playerMenu.networkId, stored, empty, SWAP, p); // from 9 on both use the same numbers
    }
}
