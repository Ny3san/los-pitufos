package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.KeyBindingAccessor;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.List;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Presses the use key after a hit, so the game itself raises and lowers the sword. */
public final class BlockHit extends HitTap {
    private static final String HITS = "After Hits", RANGE = "In Range";
    /** Ticks from one block to the next, as long as a hit keeps a player immune: in between you can hit. */
    private static final int AGAIN = 10;

    private final ModeSetting when = add(new ModeSetting("When", HITS, HITS, RANGE)
        .desc("After Hits: after each of your hits. In Range: again and again while an opponent is near, and at once when you are hit."));
    private final NumberSetting range = add(new NumberSetting("Range", 3.5, 1, 6, 0.1).suffix(" blocks").desc("How near the opponent has to be."));
    private final BoolSetting attacking = add(new BoolSetting("Only Attacking", true).desc("Only while you hold the attack button."));
    { for (var row : List.of(range, attacking)) row.visibleWhen(() -> when.is(RANGE)); }

    private int left, again;

    public BlockHit() { super("BlockHit", "Blocks with your sword for a moment after your hits on players.", "Blocks", false); }

    private static boolean sword() {
        ItemStack held = mc.player == null ? null : mc.player.getItemInHand();
        return held != null && held.getItem() instanceof SwordItem;
    }

    @Override
    void tap(int ticks) {
        KeyBinding use = mc.options.useKey;
        int key = use.getKeyCode();
        if (ticks > 0 && sword()) {
            left = ticks;
            KeyBinding.set(key, true);
            ((KeyBindingAccessor) use).pitufos$clicks(1);
        } else if (left > 0) {
            left = 0;
            // the player may hold the button too; mouse buttons are numbered from -100
            boolean held = mc.screen == null && (key < 0 ? Mouse.isButtonDown(key + 100) : Keyboard.isKeyDown(key));
            KeyBinding.set(key, held);
            // The hit wears the sword, the server sends it again and the game forgets the block without a word: the server would keep it up.
            if (!held && sword() && !mc.player.hasItemInUse()) mc.interactionManager.stopUsingHand(mc.player);
        }
    }

    @Override boolean afterHits() { return when.is(HITS); }

    private void block(LocalClientPlayerEntity p) {
        if (again > 0) again--;
        if (p != null && p.damagedTimer == CombatRules.IMMUNE) again = 0;
        if (again > 0 || left > 0 || !CombatRules.canAct(p) || !sword() || !traded() || attacking.on() && !mc.options.attackKey.isPressed()
            || CombatRules.aimed(p, range.dbl(), 180) == null) return;
        again = AGAIN;
        if (rolled()) tap(holdTicks());
    }

    @Override
    public void onPreTick() {
        if (left == 1 || left > 0 && (!sword() || mc.screen != null)) tap(0);
        else if (left > 0) left--;
        if (when.is(RANGE)) block(mc.player);
        super.onPreTick();
    }
}
