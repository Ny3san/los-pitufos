package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Throws a wind charge at the floor just before the landing. Its burst makes the server count the fall from there.
 * shortcut: looks for the floor straight below, so a fast sideways fall onto uneven ground can be mistimed; follow the flight if that matters.
 */
public final class AntiFallDamage extends Combo {
    /** A wind charge flies this much faster than the player and starts this far below the eyes. */
    private static final double CHARGE_SPEED = 1.5, BELOW_EYES = 0.1;
    private static final int LONGEST = 10;
    /** The head starts to turn down this many ticks before the throw. */
    private static final int TURN_TICKS = 5;

    { addBindMode(); }

    private final NumberSetting minFall = add(new NumberSetting("Min Fall Distance", 3.5, 3, 30, 0.5).suffix(" blocks")
        .desc("Only for falls of at least this many blocks, up to the landing."));
    // Not the 1.2 of Prestige: measured here, that took 2 to 4 charges and once came too late.
    private final NumberSetting burst = add(new NumberSetting("Burst Height", 2.2, 0.2, 2.2, 0.1).suffix(" blocks")
        .desc("Throws once the burst catches you at most this far above the floor. Lower throws you up harder, and the next fall costs another charge."));
    private final NumberSetting mace = add(new NumberSetting("Mace Suppress Range", 6, 0, 12, 0.5).suffix(" blocks")
        .desc("Does nothing while you have a mace and an enemy is this close: a mace hit takes the fall damage too. 0 always throws."));

    /** Height of the last burst: the server counts the fall from there until the player lands. */
    private double from = Double.POSITIVE_INFINITY;

    public AntiFallDamage() {
        super("AntiFallDamage", "Throws a wind charge under you just before you land, so the fall does no damage.", "Spear x Mace", false);
        addSwapBack();
    }

    @Override
    void watch(LocalPlayer p) {
        if (p.onGround()) {
            from = Double.POSITIVE_INFINITY;
            return;
        }
        double fall = p.getDeltaMovement().y;
        if (fall >= 0 || p.fallDistance <= 0 || p.isFallFlying() || p.getAbilities().flying || p.getAbilities().invulnerable
                || p.hasEffect(MobEffects.SLOW_FALLING)) return;
        int slot = AnchorMacro.findInHotbar(p, Items.WIND_CHARGE);
        if (slot == AnchorMacro.NO_SLOT || p.getCooldowns().isOnCooldown(p.getInventory().getItem(slot))) return;
        if (mace.dbl() > 0 && AnchorMacro.findInHotbar(p, Items.MACE) != AnchorMacro.NO_SLOT && CombatRules.closest(p, mace.dbl()) != null) return;
        double drop = CombatRules.drop(p);
        if (Math.min(p.fallDistance, from - p.getY()) + drop < minFall.dbl()) return;
        double carried = CombatRules.carried(p).y;
        Vec3 down = p.getEyePosition().add(Vec3.directionFromRotation(89.9f, p.getYRot()));
        for (int ahead = 0; ahead <= TURN_TICKS && drop > 0; ahead++) {
            double height = burstHeight(drop, p.getEyeHeight(), fall, carried);
            drop += fall;
            carried = fall;
            fall = nextFall(fall);
            boolean last = burstHeight(drop, p.getEyeHeight(), fall, carried) <= 0; // the tick after would be too late
            if (height <= 0 || height > burst.dbl() && !last) continue;
            if (ahead > 0) {
                Rotations.silent(p, down);
                return;
            }
            from = p.getY() - drop + carried + height;
            Rotations.snap(p, down); // there already, unless the fall was too short to turn in time
            swap.to(p, slot);
            CombatRules.useHeld(p);
            return;
        }
    }

    private static double nextFall(double fall) { return (fall - 0.08) * 0.98; }

    /**
     * How high the feet are when a charge thrown now hits the floor {@code drop} blocks below them; 0 or less when the
     * player lands first. {@code fall} is the move of this tick and {@code carried} the one of the last, which the charge gets.
     */
    static double burstHeight(double drop, double eyes, double fall, double carried) {
        double charge = drop + eyes - BELOW_EYES, feet = drop;
        for (int tick = 0; tick < LONGEST; tick++) {
            charge += carried - CHARGE_SPEED;
            feet += fall;
            fall = nextFall(fall);
            if (charge <= 0 || feet <= 0) return feet;
        }
        return Double.POSITIVE_INFINITY;
    }

    @Override void step(LocalPlayer p) {}
}
