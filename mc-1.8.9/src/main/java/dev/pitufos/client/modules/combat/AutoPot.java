package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.effect.StatusEffect;
import net.minecraft.item.ItemStack;
import net.minecraft.item.PotionItem;
import net.minecraft.util.math.Vec3d;

/** Throws a healing splash potion at the player's feet. */
public final class AutoPot extends Combo {
    /** A splash reaches this far. */
    private static final double SPLASH = 4;
    /** Longest wait for a thrown potion to heal before the next one. */
    private static final int LAND_TICKS = 15;
    /** Least health at once that only a potion gives. */
    private static final float POTION_STEP = 2;
    private static final String AUTO = "Auto", HOLDING = "While Holding";

    { addBindMode(); }
    private final ModeSetting mode = add(new ModeSetting("Mode", AUTO, AUTO, HOLDING)
        .desc("Auto: takes the potion from your hotbar. While Holding: only throws with the potion already in your hand."));
    private final NumberSetting health = add(new NumberSetting("Health", 10, 1, 20, 0.5).suffix(" HP").desc("Throws at this health or below. One heart is 2 HP."));
    private final NumberSetting pitch = add(new NumberSetting("Pitch", 70, 30, 90, 1).suffix("°")
        .desc("Throws this steeply. 90 is straight down; less throws in front of you, for when you run."));

    private final NumberSetting two = add(new NumberSetting("Two Potions At", 0, 0, 20, 0.5).suffix(" HP")
        .desc("At this health or below it throws a second one right after the first. 0: never."));
    private float lowest;
    private boolean second;
    private int wait = -1, slot;

    public AutoPot() {
        super("AutoPot", "Throws a splash potion of healing at your feet when your health is low.", "Nether Pot", false);
        addExtras();
        addDelay(0, 0, "Random time after your health gets that low.");
        addSwapBack(0, 0);
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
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
        slot = CombatRules.findInHotbar(p, stack -> splash(stack, StatusEffect.INSTANT_HEALTH));
        if (slot == CombatRules.NO_SLOT || mode.is(HOLDING) && slot != p.inventory.selectedSlot || tooHigh(p)) return;
        if (!Rotations.silent(p, p.getEyePosition(1).add(CombatRules.direction(Math.min(pitch.dbl(), 89.9), p.yaw)))) return;
        wait = LAND_TICKS;
        second = mode.is(AUTO) && p.getHealth() <= two.dbl();
        begin(2);
    }

    /** The server knows the rotation now. */
    @Override
    void step(LocalClientPlayerEntity p) {
        swap.to(p, slot);
        CombatRules.useHeld(p);
        slot = second ? CombatRules.find(p, 0, 9, stack -> stack != p.inventory.getSelectedItem() && splash(stack, StatusEffect.INSTANT_HEALTH)) : CombatRules.NO_SLOT;
        second = false;
        if (slot == CombatRules.NO_SLOT) end("thrown");
    }

    /** The potion would break too far below. */
    private static boolean tooHigh(LocalClientPlayerEntity p) {
        return CombatRules.ray(new Vec3d(p.x, p.y + 0.1, p.z), new Vec3d(p.x, p.y - SPLASH, p.z), true) == null;
    }

    /** A splash potion, with {@code wanted} among its effects unless that is null. */
    static boolean splash(ItemStack stack, StatusEffect wanted) {
        if (stack == null || !(stack.getItem() instanceof PotionItem potion) || !PotionItem.isSplashPotion(stack.getMetadata())) return false;
        var effects = potion.getPotionEffects(stack);
        return wanted == null || effects != null && effects.stream().anyMatch(effect -> effect.getId() == wanted.id);
    }
}
