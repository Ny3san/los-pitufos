package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.game.inventory.SurvivalInventoryScreen;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;

/**
 * Wears the best armor of the inventory. An empty armor slot takes one shift click. A worn piece changes places by number keys, so
 * nothing is ever on the cursor: the game would throw that away when the inventory closes.
 */
public final class AutoArmor extends Module {
    /** {@code clickSlot} modes: a shift click, and a number key over a slot. */
    private static final int SHIFT = 1, SWAP = 2;

    { addBindMode(); }
    private final ModeSetting mode = add(CombatRules.style("Legit: only while your inventory is open. Blatant: also with it closed, while you stand still."));
    private final RangeSetting delay = add(CombatRules.ms("Delay", 100, 150, 500).desc("Random time before each click."));

    private int wait = -1;
    /** The hotbar slot {@code lent} holds a piece from this inventory slot, which has the item of the hotbar until then. */
    private int from = CombatRules.NO_SLOT, lent;

    public AutoArmor() { super("AutoArmor", "Puts on the best armor from your inventory.", Category.COMBAT, "HG / SkyWars"); }

    @Override
    public void onDisable() {
        wait = -1;
        from = CombatRules.NO_SLOT;
    }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (!allowed(p)) {
            onDisable();
            return;
        }
        int type = 0, piece = CombatRules.NO_SLOT;
        for (; type < 4 && (piece = better(p, type)) == CombatRules.NO_SLOT; type++) {}
        if (piece == CombatRules.NO_SLOT && from == CombatRules.NO_SLOT) {
            wait = -1;
            return;
        }
        if (wait < 0) wait = CombatRules.ticks(delay);
        if (wait-- > 0 || !CombatRules.canSwitchSlot()) return;
        wait = -1;
        if (from != CombatRules.NO_SLOT && piece != lent) { // the piece is on: the hotbar gets its item back
            click(p, from, lent, SWAP);
            from = CombatRules.NO_SLOT;
        } else if (p.inventory.getArmor(3 - type) == null) click(p, piece < 9 ? piece + 36 : piece, 0, SHIFT);
        else if (piece < 9) click(p, 5 + type, piece, SWAP);
        else {
            lent = CombatRules.find(p, 0, 9, stack -> stack == null);
            if (lent == CombatRules.NO_SLOT) lent = (p.inventory.selectedSlot + 1) % 9;
            from = piece;
            click(p, from, lent, SWAP);
        }
    }

    private boolean allowed(LocalClientPlayerEntity p) {
        if (p == null || !p.isAlive() || p.inventory.getCursorItem() != null || Combo.busy()) return false;
        return mc.screen instanceof SurvivalInventoryScreen || mode.is(CombatRules.BLATANT) && CombatRules.canAct(p) && p.onGround
            && p.input.movementForward == 0 && p.input.movementSideways == 0 && Math.hypot(p.velocityX, p.velocityZ) < 0.01;
    }

    private static void click(LocalClientPlayerEntity p, int slot, int button, int how) {
        CombatRules.clicked = true;
        mc.interactionManager.clickSlot(p.playerMenu.networkId, slot, button, how, p); // from 9 to 35 the menu has the numbers of the inventory
    }

    /** The inventory slot with the best piece of this type (0 helmet to 3 boots) when it is better than the worn one. */
    private static int better(LocalClientPlayerEntity p, int type) {
        int best = CombatRules.NO_SLOT, most = worth(p.inventory.getArmor(3 - type), type);
        for (int slot = 0; slot < 36; slot++) {
            int worth = worth(p.inventory.getItem(slot), type);
            if (worth <= most) continue;
            most = worth;
            best = slot;
        }
        return best;
    }

    /** Armor points plus the points of Protection, both about 4% less damage each; 0 for anything else. */
    private static int worth(ItemStack stack, int type) {
        if (stack == null || !(stack.getItem() instanceof ArmorItem armor) || armor.slot != type) return 0;
        return armor.protection + Enchantment.PROTECTION.getExtraProtection(EnchantmentHelper.getLevel(Enchantment.PROTECTION.id, stack), DamageSource.GENERIC);
    }
}
