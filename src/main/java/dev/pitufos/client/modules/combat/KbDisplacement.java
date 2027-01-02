package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The extra knockback of a sprint hit goes where the server last saw the attacker look. Turns to the side first
 * and sends the hit in the tick after. The sprint reset between two hits is up to the player or W-Tap.
 */
public final class KbDisplacement extends Combo {
    private static final String LEFT = "Left", RIGHT = "Right", RANDOM = "Random", STRAFE = "Strafe", SMART = "Smart";
    /** Vanilla gives the sprint knockback only above this charge. */
    private static final float SPRINT_CHARGE = 0.9f;

    /** Beyond this no forward key fits the turned walk, and without one the sprint would end. */
    private static final float WALKABLE = 60;

    /** Smart: how far the sprint shove carries the target, and how far down a ledge is looked for. */
    private static final double KB_REACH = 3.5, FLOOR = 16;

    { addBindMode(); }

    private final BoolSetting playersOnly = add(new BoolSetting("Players Only", true).desc("Leaves your hits on mobs alone."));
    private final BoolSetting requireSprint = add(new BoolSetting("Require Sprint", true)
        .desc("Only sprint hits. Off: also hits with a Knockback weapon or without a sprint, whose own push stays the same."));
    private final NumberSetting minAngle = add(new NumberSetting("Min Angle", 60, 5, 180, 5).suffix("°")
        .desc("Every hit turns by a random angle from this one to Max Angle. 180 pulls the opponent towards you. Above 60 you step that way for one tick."));
    private final NumberSetting maxAngle = add(new NumberSetting("Max Angle", 75, 5, 180, 5).suffix("°"));
    private final ModeSetting side = add(new ModeSetting("Direction", RIGHT, LEFT, RIGHT, RANDOM, STRAFE, SMART)
        .desc("Where the opponent should fly, seen from you. Strafe: away from the side you walk to. Smart: whichever side shoves them over the deeper ledge or void."));

    { addExtras(); }

    private final NumberSetting chance = add(CombatRules.chance().desc("How many of your hits are turned."));
    private final BoolSetting onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
        .desc("Skips hits that deal no damage because the last one was too recent."));

    private LivingEntity target;
    private float from, yaw, pitch, angle;
    private boolean turned;
    /** The head has turned as far as the player can still walk ahead. */
    private boolean walked;
    /** Strafe: the last side, for hits without a strafe key. */
    private boolean right = true;

    public KbDisplacement() {
        super("KbDisplacement", "Your charged sprint hits push the opponent to the side. The hit lands a few ticks later, once the head has turned.", "Sword", false);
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
        else if (side.is(SMART)) right = smartRight(p, other);
        else if (!side.is(STRAFE)) right = side.is(RIGHT);
        else if (keys.left() != keys.right()) right = keys.left();
        float low = Math.min(minAngle.flt(), maxAngle.flt());
        angle = low + ThreadLocalRandom.current().nextFloat() * (Math.max(minAngle.flt(), maxAngle.flt()) - low);
        from = p.getYRot();
        yaw = from + (right ? angle : -angle);
        turned = walked = false;
        pitch = p.getXRot();
        turn(p);
        begin(turned ? 1 : 3);
    }

    private void turn(LocalPlayer p) {
        // Beyond WALKABLE the player runs to the side, away from the target, so the rest of the way takes one tick.
        boolean far = angle > WALKABLE, second = far && walked;
        Vec3 point = p.getEyePosition().add(Vec3.directionFromRotation(pitch, far && !second ? from + Math.copySign(WALKABLE, yaw - from) : yaw).scale(8));
        if (second) {
            Rotations.snap(p, point);
            Rotations.keepForward();
            turned = true;
        } else if (Rotations.silent(p, point)) {
            walked = true;
            turned = !far;
        }
    }

    @Override
    void step(LocalPlayer p) {
        if (!turned) {
            turn(p);
            return;
        }
        Rotations.clear(); // the crosshair is back on the target, the server still has the turned yaw
        if (opponent(p) != target) {
            end("target left the crosshair");
            return;
        }
        AutoShieldBreaker.hit(p, target);
        end("hit sent");
    }

    /** Smart: the side whose shove drops the target farther. A tie keeps the last side, so flat ground does not jitter. */
    private boolean smartRight(LocalPlayer p, LivingEntity target) {
        float mid = (Math.min(minAngle.flt(), maxAngle.flt()) + Math.max(minAngle.flt(), maxAngle.flt())) / 2f;
        double r = drop(target, p.getYRot() + mid), l = drop(target, p.getYRot() - mid);
        return r == l ? right : r > l;
    }

    /** Deepest fall the target meets if it is shoved along {@code yaw}, sampled up to {@link #KB_REACH} blocks away. */
    private static double drop(LivingEntity target, float yaw) {
        Vec3 dir = Vec3.directionFromRotation(0, yaw); // pitch 0: already a flat unit vector
        Vec3 feet = target.position();
        double deepest = 0;
        for (double d = 0.5; d <= KB_REACH; d += 0.5) {
            Vec3 at = feet.add(dir.scale(d));
            AABB body = new AABB(at.x - 0.3, at.y, at.z - 0.3, at.x + 0.3, at.y + target.getBbHeight(), at.z + 0.3);
            if (!target.level().noCollision(body)) break; // a wall stops the shove here
            var floor = target.level().clip(new ClipContext(at, at.subtract(0, FLOOR, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, target));
            double fall = floor.getType() == HitResult.Type.MISS ? Double.POSITIVE_INFINITY : at.y - floor.getLocation().y;
            if (fall > deepest) deepest = fall;
        }
        return deepest;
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
