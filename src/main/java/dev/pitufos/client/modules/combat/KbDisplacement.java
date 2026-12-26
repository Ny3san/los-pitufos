package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The extra knockback of a sprint hit goes where the server last saw the attacker look. Turns to the side for one tick
 * and sends the hit in the next one. The sprint reset between two hits is up to the player or W-Tap.
 */
public final class KbDisplacement extends Combo {
    private static final String LEFT = "Left", RIGHT = "Right", RANDOM = "Random", STRAFE = "Strafe";
    /** Vanilla gives the sprint knockback only above this charge. */
    private static final float SPRINT_CHARGE = 0.9f;

    /** Beyond this no forward key fits the turned walk, and without one the sprint would end. */
    private static final float WALKABLE = 60;

    { addBindMode(); }

    private final BoolSetting playersOnly = add(new BoolSetting("Players Only", true).desc("Leaves your hits on mobs alone."));
    private final BoolSetting requireSprint = add(new BoolSetting("Require Sprint", true)
        .desc("Only sprint hits. Off: also hits with a Knockback weapon or without a sprint, whose own push stays the same."));
    private final NumberSetting minAngle = add(new NumberSetting("Min Angle", 60, 5, 180, 5).suffix("°")
        .desc("Every hit turns by a random angle from this one to Max Angle. 180 pulls the opponent towards you. Above 60 you step that way for one tick."));
    private final NumberSetting maxAngle = add(new NumberSetting("Max Angle", 75, 5, 180, 5).suffix("°"));
    private final ModeSetting side = add(new ModeSetting("Direction", RIGHT, LEFT, RIGHT, RANDOM, STRAFE)
        .desc("Where the opponent should fly, seen from you. Strafe: away from the side you walk to."));

    { addExtras(); }

    private final NumberSetting chance = add(CombatRules.chance().desc("How many of your hits are turned."));
    private final BoolSetting onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
        .desc("Skips hits that deal no damage because the last one was too recent."));

    private LivingEntity target;
    /** Strafe: the last side, for hits without a strafe key. */
    private boolean right = true;

    public KbDisplacement() {
        super("KbDisplacement", "Your charged sprint hits push the opponent to the side. The hit lands one tick later.", "Sword", false);
    }

    @Override
    void watch(LocalPlayer p) {
        if (requireSprint.on() && !p.isSprinting() || p.getAttackStrengthScale(0.5f) <= SPRINT_CHARGE) return;
        LivingEntity other = opponent(p);
        if (other == null || onlyVulnerable.on() && !CombatRules.vulnerable(p, other) || !mc.options.keyAttack.consumeClick()) return;
        if (!CombatRules.roll(chance)) {
            AutoShieldBreaker.hit(p, other); // the click is taken already
            return;
        }
        target = other;
        var keys = p.input.keyPresses;
        if (side.is(RANDOM)) right = ThreadLocalRandom.current().nextBoolean();
        else if (!side.is(STRAFE)) right = side.is(RIGHT);
        else if (keys.left() != keys.right()) right = keys.left();
        float low = Math.min(minAngle.flt(), maxAngle.flt()), angle = low + ThreadLocalRandom.current().nextFloat() * (Math.max(minAngle.flt(), maxAngle.flt()) - low);
        float yaw = p.getYRot() + (right ? angle : -angle);
        Rotations.silent(p, p.getEyePosition().add(Vec3.directionFromRotation(p.getXRot(), yaw).scale(8)), 180);
        if (angle > WALKABLE) Rotations.keepForward();
        begin(1);
    }

    @Override
    void step(LocalPlayer p) {
        Rotations.clear(); // the crosshair is back on the target, the server still has the turned yaw
        if (opponent(p) != target) {
            end("target left the crosshair");
            return;
        }
        AutoShieldBreaker.hit(p, target);
        end("hit sent");
    }

    private LivingEntity opponent(LocalPlayer p) {
        Player player = AutoShieldBreaker.crosshairPlayer(p);
        return player == null && !playersOnly.on() && mc.hitResult instanceof EntityHitResult hit && hit.getEntity() instanceof LivingEntity mob
            && !(mob instanceof Player) && mob.isAlive() ? mob : player;
    }

    @Override
    void stopped() {
        Rotations.clear();
        target = null;
    }
}
