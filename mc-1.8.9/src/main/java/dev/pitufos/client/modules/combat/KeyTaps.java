package dev.pitufos.client.modules.combat;

import net.minecraft.client.entity.living.player.Input;

/** Movement keys the combat modules press or let go of, in ticks left. It counts down with the player's own ticks, so nothing gets stuck. */
public final class KeyTaps {
    static int jump, back, letGo, sneak, walk;

    /** Called once per tick with the keys the game just read. */
    public static void apply(Input keys) {
        if (walk > 0) walk--;
        if (sneak > 0) {
            sneak--;
            if (!keys.sneaking) {
                keys.sneaking = true;
                walk(keys, keys.movementForward, keys.movementSideways);
            }
        }
        if (jump <= 0 && back <= 0 && letGo <= 0) return;
        if (back > 0) walk(keys, -1, Math.signum(keys.movementSideways));
        else if (letGo > 0) walk(keys, Math.min(0, Math.signum(keys.movementForward)), Math.signum(keys.movementSideways));
        keys.jumping |= jump > 0;
        jump--;
        back--;
        letGo--;
    }

    /** The player goes on without the sprint. */
    public static boolean walks() { return walk > 0; }

    /** Sets the walking keys, each 1, 0 or -1, the way {@code KeyboardInput} does. */
    public static void walk(Input keys, float forward, float left) {
        float speed = keys.sneaking ? 0.3f : 1;
        keys.movementForward = forward * speed;
        keys.movementSideways = left * speed;
    }

    private KeyTaps() {}
}
