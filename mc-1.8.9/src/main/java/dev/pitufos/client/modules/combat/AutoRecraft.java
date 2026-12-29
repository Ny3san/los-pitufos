package dev.pitufos.client.modules.combat;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import dev.pitufos.client.setting.RangeSetting;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.Blocks;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;

/**
 * Crafts mushroom stews in the grid of the inventory: bowls, each ingredient, the soups, and what is left goes back. Stews with cactus
 * or cocoa are a recipe of the server: this side learns only from its answer that they work.
 */
public final class AutoRecraft extends Module {
    /** Longest wait for the result, in ticks. */
    private static final int ANSWER = 20;
    private static final int COCOA = 3;
    private static final List<List<ItemStack>> RECIPES = List.of(
        List.of(new ItemStack(Items.BOWL), new ItemStack(Blocks.BROWN_MUSHROOM), new ItemStack(Blocks.RED_MUSHROOM)),
        List.of(new ItemStack(Items.BOWL), new ItemStack(Blocks.CACTUS)),
        List.of(new ItemStack(Items.BOWL), new ItemStack(Items.DYE, 1, COCOA)));

    { addBindMode(); }
    private final ModeSetting mode = add(CombatRules.style("Legit: only while your inventory is open, with a pause between the parts. Blatant: one click per tick, also with it closed while you stand still."));
    private final RangeSetting delay = add(new RangeSetting("Delay", 150, 300, 0, 1000).suffix(" ms").desc("Random time before the bowls, each ingredient and the soups."));
    { delay.visibleWhen(() -> mode.is(CombatRules.LEGIT)); }
    private final NumberSetting left = add(new NumberSetting("Soups Left", 4, 0, 35, 1).desc("Starts with this many soups or fewer in your inventory."));

    /** What is being crafted, null when nothing is. */
    private List<ItemStack> recipe;
    /** Two for each part (take, put), then the soups, then the four cells of the grid. */
    private int step;
    private int wait, age;
    /** Takes half of each stack: the soups need the room, and the rest finds its stack again. */
    private boolean half;
    /** Recipes this server does not have. */
    private final Set<List<ItemStack>> refused = new HashSet<>();
    private Object world;

    public AutoRecraft() { super("AutoRecraft", "Crafts new soups from bowls and mushrooms, cactus or cocoa beans.", Category.COMBAT, "HG / SkyWars"); }

    @Override
    public void onDisable() {
        recipe = null;
        refused.clear();
    }

    @Override
    public void onPreTick() {
        LocalClientPlayerEntity p = mc.player;
        if (world != mc.world) onDisable();
        world = mc.world;
        if (p == null || !p.isAlive()) recipe = null;
        else if (!CombatRules.canClickInventory(p, mode)) {
            if (mode.is(CombatRules.LEGIT)) recipe = null; // the game empties the grid itself; Blatant goes on when the player stands again
        } else if (CombatRules.canSwitchSlot() && (recipe != null || start(p)) && wait-- <= 0) act(p);
    }

    private boolean start(LocalClientPlayerEntity p) {
        if (p.inventory.getCursorItem() != null) return false;
        for (int cell = 1; cell <= 4; cell++) if (p.playerMenu.getSlot(cell).getItem() != null) return false; // the player crafts something
        int soups = 0, free = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = p.inventory.getItem(slot);
            if (stack == null) free++;
            else if (stack.getItem() == Items.MUSHROOM_STEW) soups++;
        }
        if (soups > left.intValue()) return false;
        for (List<ItemStack> parts : RECIPES) {
            if (refused.contains(parts)) continue;
            int least = 64, rests = 0;
            for (ItemStack part : parts) least = Math.min(least, size(p, biggest(p, part)));
            for (ItemStack part : parts) if (size(p, biggest(p, part)) > least) rests++;
            half = least + rests > free + parts.size();
            if (least == 0 || half && free == 0) continue;
            recipe = parts;
            step = age = 0;
            wait = pause();
            return true;
        }
        return false;
    }

    private int pause() { return mode.is(CombatRules.LEGIT) ? CombatRules.ticks(delay) : 0; }

    private void act(LocalClientPlayerEntity p) {
        int take = recipe.size() * 2;
        if (step < take) {
            boolean put = step % 2 == 1;
            int slot = put ? CombatRules.NO_SLOT : biggest(p, recipe.get(step / 2));
            if (put ? p.inventory.getCursorItem() == null : slot == CombatRules.NO_SLOT) { // the player moved it
                step = take + 1;
                return;
            }
            if (put) CombatRules.clickInventory(p, 1 + step / 2, 0, CombatRules.PICKUP);
            else CombatRules.clickInventory(p, CombatRules.menuSlot(slot), half ? 1 : 0, CombatRules.PICKUP);
            wait = put ? pause() : 0;
            step++;
        } else if (step == take) {
            ItemStack result = p.playerMenu.getSlot(0).getItem();
            if (result != null && result.getItem() == Items.MUSHROOM_STEW) {
                CombatRules.clickInventory(p, 0, 0, CombatRules.SHIFT);
                wait = Math.max(pause(), CombatRules.late(p)); // the server may know better what is left
                step++;
            } else if (++age > ANSWER) {
                refused.add(recipe);
                mc.gui.setOverlayMessage(displayName + ": this server has no such soup", false);
                step++;
            }
        } else {
            int cell = step - take;
            while (cell <= 4 && p.playerMenu.getSlot(cell).getItem() == null) cell++;
            if (cell > 4) recipe = null;
            else CombatRules.clickInventory(p, cell, 0, CombatRules.SHIFT);
            wait = pause();
            step = take + cell + 1;
        }
    }

    private static int size(LocalClientPlayerEntity p, int slot) { return slot == CombatRules.NO_SLOT ? 0 : p.inventory.getItem(slot).size; }

    private static int biggest(LocalClientPlayerEntity p, ItemStack part) {
        int best = CombatRules.NO_SLOT;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack stack = p.inventory.getItem(slot);
            if (stack != null && stack.getItem() == part.getItem() && stack.getMetadata() == part.getMetadata() && stack.size > size(p, best)) best = slot;
        }
        return best;
    }
}
