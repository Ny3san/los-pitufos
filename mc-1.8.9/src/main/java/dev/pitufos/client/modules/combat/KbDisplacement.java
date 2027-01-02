package dev.pitufos.client.modules.combat;

import dev.pitufos.client.rotation.Rotations;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.entity.living.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.HitResult;

/**
 * The extra knockback of a sprint hit goes where the server last saw the attacker look. Turns to the side first
 * and sends the hit in the tick after. The sprint reset between two hits is up to the player or W-Tap.
 */
public final class KbDisplacement extends Combo {
    private static final String LEFT = "Left", RIGHT = "Right", RANDOM = "Random", STRAFE = "Strafe", AGAINST = "Against Strafe", SMART = "Smart";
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
    private final ModeSetting side = add(new ModeSetting("Direction", RIGHT, LEFT, RIGHT, RANDOM, STRAFE, AGAINST, SMART)
        .desc("Where the opponent should fly, seen from you. Strafe: away from the side you walk to. Smart: whichever side shoves them over the deeper ledge or void."));
    { addExtras(); }
    private final NumberSetting chance = add(CombatRules.chance().desc("How many of your hits are turned."));
    private final BoolSetting onlyVulnerable = add(new BoolSetting("Only Vulnerable", true)
        .desc("Skips hits that deal no damage because the last one was too recent."));

    private final NumberSetting rest = add(new NumberSetting("Cooldown", 0, 0, 3000, 50).whole().suffix(" ms")
        .desc("Time after a turned hit in which your hits stay as they are. 0 turns every one."));
    private int tick, restUntil;
    private LivingEntity target;
    private float yaw, pitch, angle;
    private boolean turned;
    /** The head has turned as far as the player can still walk ahead. */
    private boolean walked;
    private float from;
    /** Strafe: the last side, for hits without a strafe key. */
    private boolean right = true;

    public KbDisplacement() { super("KbDisplacement", "Your sprint hits push the opponent to the side. The hit lands a few ticks later, once the head has turned.", "Sword", false); }

    @Override
    public void onPreTick() {
        tick++;
        super.onPreTick();
    }

    @Override
    void watch(LocalClientPlayerEntity p) {
        if (tick < restUntil) return;
        LivingEntity other = requireSprint.on() && !p.isSprinting() ? null : opponent(p);
        if (other == null || onlyVulnerable.on() && !CombatRules.vulnerable(p, other) || !mc.options.attackKey.consumeClick()) return;
        if (!CombatRules.roll(chance)) {
            CombatRules.hit(p, other); // the click is taken already
            return;
        }
        target = other;
        restUntil = tick + CombatRules.ticks(rest);
        if (side.is(RANDOM)) right = ThreadLocalRandom.current().nextBoolean();
        else if (side.is(SMART)) right = smartRight(p, other);
        else if (!side.is(STRAFE) && !side.is(AGAINST)) right = side.is(RIGHT);
        else if (p.input.movementSideways != 0) right = p.input.movementSideways > 0 == side.is(STRAFE); // above 0 is the left key
        float low = Math.min(minAngle.flt(), maxAngle.flt());
        angle = low + ThreadLocalRandom.current().nextFloat() * (Math.max(minAngle.flt(), maxAngle.flt()) - low);
        from = p.yaw;
        yaw = from + (right ? angle : -angle);
        turned = walked = false;
        pitch = p.pitch;
        turn(p);
        begin(turned ? 1 : 3);
    }

    private void turn(LocalClientPlayerEntity p) {
        // Beyond WALKABLE the player runs to the side, away from the target, so the rest of the way takes one tick.
        boolean far = angle > WALKABLE, second = far && walked;
        Vec3d point = p.getEyePosition(1).add(CombatRules.scale(CombatRules.direction(pitch, far && !second ? from + Math.copySign(WALKABLE, yaw - from) : yaw), 8));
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
    void step(LocalClientPlayerEntity p) {
        if (!turned) {
            turn(p);
            return;
        }
        Rotations.clear(); // the crosshair is back on the target, the server still has the turned yaw
        if (opponent(p) == target) CombatRules.hit(p, target);
        end("over");
    }

    /** Smart: the side whose shove drops the target farther. A tie keeps the last side, so flat ground does not jitter. */
    private boolean smartRight(LocalClientPlayerEntity p, LivingEntity target) {
        float mid = (minAngle.flt() + maxAngle.flt()) / 2;
        double r = drop(target, p.yaw + mid), l = drop(target, p.yaw - mid);
        return r == l ? right : r > l;
    }

    /** Deepest fall the target meets if it is shoved along {@code yaw}, sampled up to {@link #KB_REACH} blocks away. */
    private static double drop(LivingEntity target, float yaw) {
        double deepest = 0;
        for (double d = 0.5; d <= KB_REACH; d += 0.5) {
            Vec3d by = CombatRules.scale(CombatRules.direction(0, yaw), d), at = new Vec3d(target.x + by.x, target.y, target.z + by.z);
            if (!mc.world.getCollisions(target, target.getShape().moved(by.x, 0.01, by.z)).isEmpty()) break; // a wall stops the shove here
            HitResult floor = CombatRules.ray(at, at.add(0, -FLOOR, 0), true);
            deepest = Math.max(deepest, floor == null ? FLOOR : at.y - floor.facePos.y);
        }
        return deepest;
    }

    private LivingEntity opponent(LocalClientPlayerEntity p) {
        Entity entity = CombatRules.crosshairEntity();
        if (entity instanceof PlayerEntity player) return CombatRules.enemy(p, player) ? player : null;
        return !playersOnly.on() && entity instanceof LivingEntity mob && mob.isAlive() ? mob : null;
    }

    @Override
    void stopped() {
        Rotations.clear();
        target = null;
    }
}
