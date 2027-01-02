package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Throws a healing splash potion at the player's feet. */
public final class AutoPot extends Combo {
    /** A splash reaches this far. */
    private static final double SPLASH = 4;
    /** Longest wait for a thrown potion to heal before the next one. */
    static final int LAND_TICKS = 15;
    /** Least health at once that only a potion gives. */
    private static final float POTION_STEP = 2;

    private static final String AUTO = "Auto", HOLDING = "While Holding";

    { addBindMode(); }

    private final ModeSetting mode = add(new ModeSetting("Mode", AUTO, AUTO, HOLDING)
        .desc("Auto: takes the potion from your hotbar. While Holding: only throws with the potion already in your hand."));
    private final NumberSetting health = add(new NumberSetting("Health", 10, 1, 20, 0.5).suffix(" HP"));
    private final NumberSetting pitch = add(pitch());

    private float lowest;
    private int wait = -1;

    public AutoPot() {
        super("AutoPot", "Throws a splash potion of healing at your feet when your health is low.", "Nether Pot", false);
        health.desc("Throws at this health or below. One heart is 2 HP.");
        addExtras();
        addDelay(0, 0, "Random time after your health gets that low.");
        addSwapBack();
    }

    @Override
    void watch(LocalPlayer p) {
        if (p.getHealth() > health.dbl()) {
            wait = -1;
            return;
        }
        // The last potion healed, but not enough. Regeneration comes in smaller steps.
        if (wait < 0 || p.getHealth() >= lowest + POTION_STEP) wait = CombatRules.ticks(delay);
        lowest = p.getHealth();
        if (wait > 0) {
            wait--;
            return;
        }
        int slot = splash(p.getMainHandItem(), MobEffects.INSTANT_HEALTH) ? p.getInventory().getSelectedSlot()
            : CombatRules.find(p, 0, 9, stack -> splash(stack, MobEffects.INSTANT_HEALTH));
        if (slot == AnchorMacro.NO_SLOT || mode.is(HOLDING) && slot != p.getInventory().getSelectedSlot() || tooHigh(p)) return;
        if (throwDown(p, swap, slot, pitch.flt())) wait = LAND_TICKS;
    }

    /** The potion would break too far below. */
    static boolean tooHigh(LocalPlayer p) {
        Vec3 feet = p.position();
        return mc.level.clip(new ClipContext(feet.add(0, 0.1, 0), feet.subtract(0, SPLASH, 0), ClipContext.Block.COLLIDER,
            ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }

    static NumberSetting pitch() {
        return new NumberSetting("Pitch", 70, 30, 90, 1).suffix("°").desc("Throws this steeply. 90 is straight down; less throws in front of you, for when you run.");
    }

    /** False while the head still turns down. */
    static boolean throwDown(LocalPlayer p, SlotSwap swap, int slot, float pitch) {
        if (!Rotations.silent(p, p.getEyePosition().add(Vec3.directionFromRotation(Math.min(pitch, 89.9f), p.getYRot())))) return false;
        swap.to(p, slot);
        CombatRules.useHeld(p);
        return true;
    }

    static boolean splash(ItemStack stack, Holder<MobEffect> wanted) {
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        if (!stack.is(Items.SPLASH_POTION) || potion == null) return false;
        for (var effect : potion.getAllEffects()) if (effect.is(wanted)) return true;
        return false;
    }

    @Override void step(LocalPlayer p) {}
}
