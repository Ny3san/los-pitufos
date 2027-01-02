package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.MobType;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.HitResult;

/** Takes the fastest tool of the hotbar for the block the player breaks. */
public final class AutoTool extends Module {
    { addBindMode(); }
    private final RangeSetting delay = add(CombatRules.ms("Delay", 50, 100, 500).desc("Random time between the click and the swap."));
    private final BoolSetting weapon = add(new BoolSetting("Sword", false).desc("Also takes your best sword when you attack a player. Off: a stick or rod stays in your hand."));
    private final BoolSetting sneaking = add(new BoolSetting("Only Sneaking", false).desc("Only while you sneak."));
    private final BoolSetting swapBack = add(new BoolSetting("Swap Back", true).desc("Returns to the previous slot afterwards."));
    private final RangeSetting backDelay = add(CombatRules.ms("Swap Back Delay", 100, 150, 1000).desc("Random time after you let go of the button, so the tool stays in your hand between two blocks."));
    { backDelay.visibleWhen(swapBack::on); }
    private final NumberSetting pause = add(new NumberSetting("Fight Pause", 500, 0, 3000, 50).whole().suffix(" ms")
        .desc("Takes no tool for this long after you hit a player, so a click that slips onto a block leaves your sword in your hand. 0: off."));
    private final BoolSetting keep = add(new BoolSetting("Keep Sword", false).desc("Takes no tool while you hold a sword."));
    private final SlotSwap swap = new SlotSwap();
    private int wait, stay, truce;

    public AutoTool() { super("AutoTool", "Takes the best tool from your hotbar when you break a block.", Category.COMBAT, "BedWars"); }

    @Override public void onDisable() { leave(mc.player); }

    private void leave(LocalClientPlayerEntity p) { if (swapBack.on() && p != null) swap.back(p); else swap.forget(); }

    @Override public void onAttack(Entity target) { if (target instanceof PlayerEntity) truce = CombatRules.ticks(pause); }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (truce > 0) truce--;
        if (!CombatRules.canAct(p) || !mc.options.attackKey.isPressed() || sneaking.on() && !p.isSneaking()) {
            if (swap.pending() && (p == null || stay-- <= 0)) leave(p);
            wait = CombatRules.ticks(delay);
            return;
        }
        stay = CombatRules.ticks(backDelay);
        if (mc.crosshairTarget == null || swap.stolen(p)) return;
        boolean fight = weapon.on() && mc.crosshairTarget.entity instanceof PlayerEntity other && CombatRules.enemy(p, other);
        if (!fight && (mc.crosshairTarget.type != HitResult.Type.BLOCK || truce > 0 || keep.on() && !swap.pending() && p.getItemInHand() != null && p.getItemInHand().getItem() instanceof SwordItem) || wait-- > 0) return;
        int slot = fight ? sharpest(p) : fastest(p, mc.crosshairTarget.getPos());
        if (slot != p.inventory.selectedSlot) swap.to(p, slot);
    }

    /** The slot with the sword that hits hardest, the held slot when there is no better one. */
    private static int sharpest(LocalClientPlayerEntity p) {
        int best = p.inventory.selectedSlot;
        float damage = damage(p.inventory.getItem(best));
        for (int slot = 0; slot < 9; slot++) {
            float other = damage(p.inventory.getItem(slot));
            if (other <= damage) continue;
            damage = other;
            best = slot;
        }
        return best;
    }

    private static float damage(ItemStack stack) {
        return stack != null && stack.getItem() instanceof SwordItem sword ? sword.getAttackDamage() + EnchantmentHelper.modifyDamage(stack, MobType.UNDEFINED) : -1;
    }

    /** The game computes the speed of the held item, with its enchantments, so every slot is held for the question. */
    private static int fastest(LocalClientPlayerEntity p, BlockPos pos) {
        var block = mc.world.getBlockState(pos).getBlock();
        int now = p.inventory.selectedSlot, best = now;
        float speed = block.getMiningSpeed(p, mc.world, pos);
        try {
            for (int slot = 0; slot < 9; slot++) {
                p.inventory.selectedSlot = slot;
                float other = block.getMiningSpeed(p, mc.world, pos);
                if (other <= speed) continue;
                speed = other;
                best = slot;
            }
        } finally {
            p.inventory.selectedSlot = now;
        }
        return best;
    }
}
