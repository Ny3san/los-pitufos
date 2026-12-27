package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import net.minecraft.block.Blocks;
import net.minecraft.item.FireworksItem;
import net.minecraft.item.ItemStack;
import net.minecraft.world.HitResult;

/** Keeps clicks of the player from the blocks they would cost a fight on. Clicks of the other modules pass. */
public final class AntiMisclick extends Module {
    { addBindMode(); }
    private final BoolSetting chest = add(new BoolSetting("Open E-Chest", true).desc("Does not open ender chests while you hold a sword or axe."));
    private final BoolSetting firework = add(new BoolSetting("Ground Firework", true).desc("Does not fire a rocket from the ground."));

    public AntiMisclick() { super("AntiMisclick", "Blocks clicks that go wrong in a fight.", Category.COMBAT, "Sword"); }

    @Override
    public boolean onUseBlock(ItemStack held, HitResult hit) {
        if (held == null) return false;
        // Sneaking uses the held item instead.
        boolean opens = !mc.player.isSneaking() && mc.world.getBlockState(hit.getPos()).getBlock() == Blocks.ENDER_CHEST;
        return opens ? chest.on() && CombatRules.weapon(held) : firework.on() && held.getItem() instanceof FireworksItem;
    }
}
