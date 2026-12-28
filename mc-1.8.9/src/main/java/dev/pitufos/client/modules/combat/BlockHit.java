package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.KeyBindingAccessor;
import net.minecraft.client.options.KeyBinding;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

/** Presses the use key after a hit, so the game itself raises and lowers the sword. */
public final class BlockHit extends HitTap {
    private int left;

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

    @Override
    public void onPreTick() {
        if (left == 1 || left > 0 && (!sword() || mc.screen != null)) tap(0);
        else if (left > 0) left--;
        super.onPreTick();
    }
}
