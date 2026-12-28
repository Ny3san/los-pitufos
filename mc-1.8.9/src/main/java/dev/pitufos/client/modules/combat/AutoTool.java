package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.RangeSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.HitResult;

/** Takes the fastest tool of the hotbar for the block the player breaks. */
public final class AutoTool extends Module {
    { addBindMode(); }
    private final RangeSetting delay = add(CombatRules.ms("Delay", 50, 100, 500).desc("Random time between the click and the swap."));
    private final BoolSetting swapBack = add(new BoolSetting("Swap Back", true).desc("Returns to the previous slot afterwards."));
    private final SlotSwap swap = new SlotSwap();
    private int wait;

    public AutoTool() { super("AutoTool", "Takes the best tool from your hotbar when you break a block.", Category.COMBAT, "BedWars"); }

    @Override public void onDisable() { leave(mc.player); }

    private void leave(LocalClientPlayerEntity p) { if (swapBack.on() && p != null) swap.back(p); else swap.forget(); }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (!CombatRules.canAct(p) || !mc.options.attackKey.isPressed()) {
            if (swap.pending()) leave(p);
            wait = CombatRules.ticks(delay);
            return;
        }
        if (mc.crosshairTarget == null || mc.crosshairTarget.type != HitResult.Type.BLOCK || swap.stolen(p) || wait-- > 0) return;
        int slot = fastest(p, mc.crosshairTarget.getPos());
        if (slot != p.inventory.selectedSlot) swap.to(p, slot);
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
