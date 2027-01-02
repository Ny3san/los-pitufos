package dev.pitufos.client.modules.combat;

import dev.pitufos.client.mixin.InventoryMenuScreenAccessor;
import dev.pitufos.client.mixin.KeyBindingAccessor;
import dev.pitufos.client.mixin.MinecraftAccessor;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.game.inventory.InventoryMenuScreen;
import net.minecraft.inventory.slot.InventorySlot;
import net.minecraft.world.HitResult;
import org.lwjgl.input.Mouse;

/** Presses the attack key again and again while the player holds it. Runs before {@link HitSelect}, which may hold such a click back. */
public final class AutoClick extends Module {
    { addBindMode(); }
    private final ModeSetting style = add(CombatRules.style("Legit: the speed drifts and drops for a moment now and then, like a hand. Blatant: always inside your CPS."));
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of the clicks are made."));
    private final RangeSetting cps = add(new RangeSetting("CPS", 9, 13, 1, 20).desc("Clicks per second, a new random value for each click. The game takes one click per tick, so 20 at most."));
    private final BoolSetting weaponOnly = add(new BoolSetting("Weapon Only", true).desc("Only with a sword or axe in hand."));
    private final BoolSetting breakBlocks = add(new BoolSetting("Break Blocks", true).desc("Does not click while you look at a block, so you can still break it."));
    private final BoolSetting inventory = add(new BoolSetting("In Inventory", false)
        .desc("Also shift-clicks the slot under your mouse, again and again, while you hold shift and the left button in a chest or your inventory."));

    private final BoolSetting bursts = add(new BoolSetting("Bursts", true).desc("Now and then one to three clicks come right after each other, as fast as the game takes them."));
    { bursts.visibleWhen(() -> style.is(CombatRules.LEGIT)); }

    /** One click in this many starts a burst. */
    private static final int BURST = 25;
    private int burst;

    /** One click in this many comes late. */
    private static final int DROP = 20;
    /** Slow drift of the speed, 1 is the CPS of the row. */
    private double pace = 1;
    /** Ticks until the next click, with fractions: 13 clicks per second are not a whole number of ticks. */
    private double wait;

    public AutoClick() { super("AutoClick", "Clicks for you while you hold the attack button.", Category.COMBAT, "Sword"); }

    @Override public void onDisable() { wait = burst = 0; }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (inventory.on() && p != null && p.isAlive() && mc.screen instanceof InventoryMenuScreen screen) {
            sweep(p, screen);
            return;
        }
        if (!CombatRules.playing(p) || !mc.options.attackKey.isPressed() || weaponOnly.on() && !CombatRules.weapon(p.getItemInHand())) {
            wait = 1; // the press itself is a click
            return;
        }
        if (wait > 0) wait--;
        if (wait > 0 || !CombatRules.canAct(p)) return;
        if (breakBlocks.on() && mc.crosshairTarget != null && mc.crosshairTarget.type == HitResult.Type.BLOCK) return;
        if (CombatRules.roll(chance)) {
            // A click into the air blocks the next ones for half a second. The game lifts that when the button goes up, as between two real clicks.
            ((MinecraftAccessor) mc).pitufos$attackCooldown(0);
            ((KeyBindingAccessor) mc.options.attackKey).pitufos$clicks(1);
        }
        pause();
    }

    private void sweep(LocalClientPlayerEntity p, InventoryMenuScreen screen) {
        InventorySlot slot = ((InventoryMenuScreenAccessor) screen).pitufos$hoveredSlot();
        if (!Mouse.isButtonDown(0) || !Screen.isShiftDown()) {
            wait = 1; // the press itself is a click
            return;
        }
        if (wait > 0) wait--;
        if (wait > 0 || slot == null || !slot.hasItem() || p.inventory.getCursorItem() != null) return;
        if (CombatRules.roll(chance)) mc.interactionManager.clickSlot(screen.menu.networkId, slot.index, 0, CombatRules.SHIFT, p);
        pause();
    }

    /** Until the next click. */
    private void pause() {
        var random = ThreadLocalRandom.current();
        boolean legit = style.is(CombatRules.LEGIT);
        if (legit && bursts.on() && burst == 0 && random.nextInt(BURST) == 0) burst = 1 + random.nextInt(3) * random.nextInt(2); // mostly a single one
        if (burst > 0) {
            burst--;
            wait++;
            return;
        }
        wait += 20.0 / cps.roll();
        if (!legit) return;
        pace = Math.clamp(pace + random.nextGaussian() * 0.05, 0.85, 1.15);
        wait *= random.nextInt(DROP) == 0 ? 2 * pace : pace;
    }
}
