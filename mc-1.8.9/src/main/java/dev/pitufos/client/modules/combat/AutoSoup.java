package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/** Drinks a mushroom stew on servers where one click on it heals at once. */
public final class AutoSoup extends Combo {
    /** Longest wait for the server to empty the bowl, and the pause after it did not. */
    private static final int ANSWER = 20, PAUSE = 100;

    { addBindMode(); }
    private final NumberSetting health = add(new NumberSetting("Health", 12, 1, 19, 0.5).suffix(" HP").desc("Drinks at this health or below. One heart is 2 HP."));
    private final BoolSetting drop = add(new BoolSetting("Drop Bowl", true).desc("Throws the empty bowl away before your slot goes back."));

    private final NumberSetting two = add(new NumberSetting("Two Soups At", 0, 0, 19, 0.5).suffix(" HP")
        .desc("At this health or below it drinks a second one right after the first. 0: never."));

    private int wait = -1, age;
    private boolean second, next;
    /** The game itself shows the stew as being eaten until the server answers. */
    private boolean drinking;

    public AutoSoup() {
        super("AutoSoup", "Drinks a mushroom stew from your hotbar when your health is low, on servers with instant soup.", "HG / SkyWars", false);
        addDelay(0, 50, "Random time after your health gets that low.");
        addSwapBack(0, 0);
    }

    static boolean soup(ItemStack stack) { return stack != null && (stack.getItem() == Items.MUSHROOM_STEW || stack.getItem() == Items.RABBIT_STEW); }

    @Override boolean ready(LocalClientPlayerEntity p) { return drinking ? CombatRules.playing(p) : super.ready(p); }
    @Override void stopped() { drinking = false; }

    @Override
    public void onDisable() {
        super.onDisable();
        wait = -1;
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        if (p.getHealth() > health.dbl()) {
            wait = -1;
            return;
        }
        if (wait < 0) wait = CombatRules.ticks(delay);
        if (wait-- > 0) return;
        second = p.getHealth() <= two.dbl();
        next = false;
        if (drink(p)) begin(ANSWER + 1);
    }

    private boolean drink(LocalClientPlayerEntity p) {
        int slot = CombatRules.findInHotbar(p, AutoSoup::soup);
        if (slot == CombatRules.NO_SLOT) return false;
        age = 0;
        drinking = true;
        swap.to(p, slot);
        CombatRules.useHeld(p);
        return true;
    }

    @Override
    void step(LocalClientPlayerEntity p) {
        if (next) {
            next = false;
            if (drink(p)) begin(ANSWER + 1); else end("no second soup");
            return;
        }
        ItemStack held = p.inventory.getSelectedItem();
        if (soup(held)) {
            if (++age < ANSWER) return;
            wait = PAUSE;
            fail("no instant soup on this server");
            return;
        }
        if (drop.on() && held != null && held.getItem() == Items.BOWL) {
            CombatRules.clicked = true;
            p.dropItem(false);
        }
        next = second; // in the next tick, after the click that drops the bowl
        second = false;
        if (!next) end("drunk");
    }
}
