package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.BlockItem;

/** Sneaks at the edge of blocks. The player walks and places. */
public final class Eagle extends Module {
    { addBindMode(); }
    private final NumberSetting edge = add(new NumberSetting("Edge Distance", 0.1, 0, 0.25, 0.05).suffix(" blocks").desc("How far over the edge you go before it sneaks."));
    private final BoolSetting vary = add(new BoolSetting("Random Edge", true).desc("Sneaks a little earlier than Edge Distance, by another random bit at every edge."));
    private final RangeSetting hold = add(CombatRules.ms("Hold Length", 50, 100, 500).desc("Keeps sneaking for a random time after there is a block under you again."));
    private final NumberSetting pitch = add(new NumberSetting("Min Pitch", 65, 0, 90, 5).suffix("°").desc("Only while you look down at least this far, as you do on a bridge. 0: always."));
    private final BoolSetting blocksOnly = add(new BoolSetting("Blocks Only", true).desc("Only with a block in your hand."));
    private final BoolSetting backwards = add(new BoolSetting("Only Backwards", false).desc("Only while you walk backwards."));
    private final BoolSetting placing = add(new BoolSetting("Only Placing", false).desc("Only while you hold the use button."));

    public Eagle() { super("Eagle", "Sneaks by itself at the edge of a block, so you can bridge without falling.", Category.COMBAT, "BedWars"); }

    /** How much earlier it sneaks at this edge, in blocks. */
    private double early;

    @Override public void onDisable() { KeyTaps.sneak = 0; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (!CombatRules.playing(p) || !p.onGround || p.abilities.flying || mc.options.jumpKey.isPressed()
            || blocksOnly.on() && (p.getItemInHand() == null || !(p.getItemInHand().getItem() instanceof BlockItem))
            || pitch.dbl() > 0 && p.pitch < pitch.dbl() || placing.on() && !mc.options.useKey.isPressed()
            || backwards.on() && !mc.options.backKey.isPressed()) return;
        if (!CombatRules.edge(p, edge.dbl() - (vary.on() ? early : 0))) return;
        if (KeyTaps.sneak == 0) early = ThreadLocalRandom.current().nextDouble(0.08);
        KeyTaps.sneak = 1 + CombatRules.ticks(hold);
    }
}
