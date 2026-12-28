package dev.pitufos.client.rotation;

import dev.pitufos.client.modules.combat.KeyTaps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.living.player.Input;
import net.minecraft.client.entity.living.player.LocalClientPlayerEntity;
import net.minecraft.entity.living.LivingEntity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

/**
 * Silent rotation: the crosshair pick, the movement packets, the walking physics and your own model (F5) use it, the camera does not.
 * The mixins of the game renderer, the players, the keyboard input and the living entity renderer swap it in. The physics must agree
 * with the packets, or GrimAC flags Simulation.
 * shortcut: no effect on yaw while riding (another packet has it there), handle it if a module needs it.
 */
public final class Rotations {
    /** Ticks the rotation outlives its last request, so short waits between clicks do not flick back. */
    private static final int HOLD_TICKS = 3;
    /** Makes {@code Math.round} snap to the nearest of the 8 key directions: 0.5 / sin(22.5°). */
    private static final double DIAGONAL = 1.30656;
    /** Farthest the head turns before the body follows, as on other players. */
    private static final float NECK = 50;
    private static float yaw, pitch;
    private static int ticksLeft;
    /** The player walks where the silent rotation looks, so a sprint survives any turn. */
    private static boolean forward;
    private static float realYaw, realPitch, realHead;
    private static boolean applied;
    /** The silent rotation of the last tick, for the model; only valid if {@link #wasActive}. */
    private static float lastYaw, lastPitch;
    private static boolean wasActive;
    /** The model's own angles while {@link #show} replaces them, else null. */
    private static float[] shown;

    /** Called once per client tick, before any module can request a rotation. */
    public static void tick() {
        wasActive = silentActive();
        lastYaw = yaw;
        lastPitch = pitch;
        if (ticksLeft > 0 && --ticksLeft == 0) forward = false;
    }

    public static boolean silentActive() { return ticksLeft > 0; }

    public static void clear() {
        ticksLeft = 0;
        forward = false;
    }

    /** Until the rotation ends, the forward key is held instead of the keys that keep the player's own direction. */
    public static void keepForward() { forward = true; }

    /** Turns towards {@code point}, at most {@code maxStep} degrees per call. Call every tick while needed. */
    public static void silent(LocalClientPlayerEntity p, Vec3d point, float maxStep) {
        if (!silentActive()) {
            yaw = p.yaw;
            pitch = p.pitch;
        }
        Vec3d d = point.subtract(p.getEyePosition(1));
        float targetYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90;
        float side = MathHelper.wrapDegrees(targetYaw - yaw);
        float up = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))) - pitch;
        yaw = complyGcd(yaw + Math.clamp(side, -maxStep, maxStep), p.yaw);
        pitch = complyGcd(pitch + Math.clamp(up, -maxStep, maxStep), p.pitch);
        ticksLeft = HOLD_TICKS;
    }

    private static boolean walks(Object entity) {
        LocalClientPlayerEntity p = Minecraft.getInstance().player;
        return entity == p && p != null && silentActive() && !p.isRiding();
    }

    /** Mixin hook: around the player's jump and walk. Other entities (and the server thread) pass through. */
    public static void applyWalking(Object entity) { if (walks(entity)) apply(); }
    public static void restoreWalking(Object entity) { if (walks(entity)) restore(); }

    /** Mixin hook: the keys that, under the silent yaw, walk closest to where {@code keys} walk under the camera yaw. */
    public static void walkKeys(LocalClientPlayerEntity p, Input keys) {
        if (!walks(p)) return;
        if (forward) {
            KeyTaps.walk(keys, 1, 0);
            return;
        }
        if (keys.movementForward == 0 && keys.movementSideways == 0) return;
        double angle = Math.atan2(keys.movementSideways, keys.movementForward) + Math.toRadians(yaw - p.yaw);
        KeyTaps.walk(keys, Math.round(Math.cos(angle) * DIAGONAL), Math.round(Math.sin(angle) * DIAGONAL));
    }

    /** Mixin hook: the player has the silent rotation until {@link #restore()}. */
    public static void apply() {
        LocalClientPlayerEntity p = Minecraft.getInstance().player;
        if (!silentActive() || p == null) return;
        realYaw = p.yaw;
        realPitch = p.pitch;
        realHead = p.headYaw;
        p.yaw = p.headYaw = yaw; // the crosshair follows the head in this version
        p.pitch = pitch;
        applied = true;
    }

    public static void restore() {
        if (!applied) return;
        applied = false;
        LocalClientPlayerEntity p = Minecraft.getInstance().player;
        p.yaw = realYaw;
        p.pitch = realPitch;
        p.headYaw = realHead;
    }

    private static float turn(float partial, float from, float to) { return from + partial * MathHelper.wrapDegrees(to - from); }

    /** Mixin hook: until {@link #hide}, your own model looks where the server and the other players see you look. */
    public static void show(LivingEntity p, float partial) {
        if (p != Minecraft.getInstance().player || !wasActive && !silentActive()) return;
        shown = new float[] {p.lastBodyYaw, p.bodyYaw, p.lastHeadYaw, p.headYaw, p.lastPitch, p.pitch};
        float head = turn(partial, wasActive ? lastYaw : p.yaw, silentActive() ? yaw : p.yaw), from = wasActive ? lastPitch : p.pitch;
        float body = turn(partial, p.lastBodyYaw, p.bodyYaw), neck = MathHelper.wrapDegrees(head - body);
        p.lastHeadYaw = p.headYaw = head;
        p.lastBodyYaw = p.bodyYaw = body + neck - Math.clamp(neck, -NECK, NECK);
        p.lastPitch = p.pitch = from + partial * ((silentActive() ? pitch : p.pitch) - from);
    }

    public static void hide(LivingEntity p) {
        if (shown == null || p != Minecraft.getInstance().player) return;
        p.lastBodyYaw = shown[0];
        p.bodyYaw = shown[1];
        p.lastHeadYaw = shown[2];
        p.headYaw = shown[3];
        p.lastPitch = shown[4];
        p.pitch = shown[5];
        shown = null;
    }

    /** Rounds an angle to the nearest mouse GCD step, relative to a base angle. */
    private static float complyGcd(float angle, float base) {
        double s = Minecraft.getInstance().options.mouseSensitivity * 0.6 + 0.2;
        float gcd = (float) (s * s * s * 8.0 * 0.15);
        if (gcd < 1e-6f) return angle;
        return base + Math.round((angle - base) / gcd) * gcd;
    }

    private Rotations() {}
}
