package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.KeyBindingAccessor;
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
    private final BoolSetting far = add(new BoolSetting("Distance Delay", true).desc("Takes up to 150 ms longer for a slot far from the last one, as a mouse does."));
    private final BoolSetting opens = add(new BoolSetting("Open Inventory", false)
        .desc("Its key opens your inventory, fills the slots and closes it again. Then the module is off."));
    private int tick, refillAt = -1, last = 9;
    /** The inventory is open because of {@link #opens}. */
    private boolean opened;

    public AutoPotRefill() { super("AutoPotRefill", "Fills your empty hotbar slots with splash potions while your inventory is open.", Category.COMBAT, "Nether Pot"); }

    @Override
    public void onDisable() {
        refillAt = -1;
        opened = false;
    }

    @Override
    public void onEnable() {
        if (!opens.on() || !CombatRules.canAct(mc.player)) return;
        opened = true;
        refillAt = tick + 2 + CombatRules.ticks(delay); // the game opens it in this tick
        ((KeyBindingAccessor) mc.options.inventoryKey).pitufos$clicks(1);
    }

    /** Extra ticks for the way of the mouse from the last slot. */
    private int way(int slot) {
        int from = last;
        last = slot;
        return far.on() ? (int) Math.round(Math.hypot(slot % 9 - from % 9, slot / 9 - from / 9) / 3) : 0;
    }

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
            if (opened) {
                if (refillAt < 0) refillAt = tick + 1 + CombatRules.ticks(delay);
                if (tick < refillAt) return;
                if (mc.screen instanceof SurvivalInventoryScreen) p.closeMenu();
                setEnabled(false);
            }
            refillAt = -1;
            return;
        }
        if (refillAt < 0) refillAt = tick + CombatRules.ticks(delay) + way(stored);
        if (tick < refillAt) return;
        refillAt = -1;
        mc.interactionManager.clickSlot(p.playerMenu.networkId, stored, empty, SWAP, p); // from 9 on both use the same numbers
    }
}
