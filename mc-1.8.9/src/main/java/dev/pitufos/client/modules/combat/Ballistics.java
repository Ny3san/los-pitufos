package dev.pitufos.client.modules.combat;

import java.util.function.BiPredicate;
import java.util.function.IntFunction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/** Flight of an ender pearl, tick by tick like {@code ThrowableEntity}: it moves, then slows down and falls. The thrower's own speed does not count in this version. */
final class Ballistics {
    /** Longest flight that is followed. */
    private static final int MAX_TICKS = 80;
    private static final double DRAG = 0.99, GRAVITY = 0.03, SPEED = 1.5, MARGIN = 0.3;

    /** Direction to throw a pearl so it meets {@code target} (its position after n ticks); null when it is out of range. */
    static Vec3d pearlAim(Vec3d from, IntFunction<Vec3d> target) {
        double drag = 1, travel = 0, falling = 0, drop = 0;
        for (int tick = 1; tick <= MAX_TICKS; tick++) {
            travel += drag;
            drop += falling;
            drag *= DRAG;
            falling = falling * DRAG + GRAVITY;
            Vec3d needed = CombatRules.scale(target.apply(tick).subtract(from).add(0, drop, 0), 1 / travel);
            if (needed.length() <= SPEED) return needed.normalize();
        }
        return null;
    }

    /** The pearl thrown along {@code look} touches {@code target}, and no block before. */
    static boolean pearlHits(Vec3d from, Vec3d look, IntFunction<Box> target, BiPredicate<Vec3d, Vec3d> blocked) {
        Vec3d speed = CombatRules.scale(look, SPEED);
        for (int tick = 1; tick <= MAX_TICKS; tick++) {
            Vec3d to = from.add(speed);
            var touch = target.apply(tick).grown(MARGIN, MARGIN, MARGIN).clip(from, to);
            if (touch != null) return !blocked.test(from, touch.facePos);
            if (blocked.test(from, to)) return false;
            from = to;
            speed = CombatRules.scale(speed, DRAG).subtract(0, GRAVITY, 0);
        }
        return false;
    }

    private Ballistics() {}
}
