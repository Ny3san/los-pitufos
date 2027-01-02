package dev.pitufos.client.rotation;

import dev.pitufos.client.modules.combat.KeyTaps;
import java.util.concurrent.ThreadLocalRandom;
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
    /** A turn as a hand makes it, in degrees per tick: this much at once, else a part of the way that grows and then shrinks. */
    private static final float SMALL = 10f, START = 0.35f, FASTER = 20f, SLOWER = 0.6f;
    /** Ticks the rotation outlives its last request, so short waits between clicks do not flick back. */
    private static final int HOLD_TICKS = 3;
    /** Makes {@code Math.round} snap to the nearest of the 8 key directions: 0.5 / sin(22.5°). */
    private static final double DIAGONAL = 1.30656;
    /** Farthest the head turns before the body follows, as on other players. */
    private static final float NECK = 50;
    private static float yaw, pitch;
    private static int ticksLeft;
    /** Degrees of the last tick of the turn, which the next one goes on from. */
    private static float speed;
    /** The last {@link #silent} has not arrived: whoever clicks waits for it. */
    public static boolean turning;
    /** No module aims any more: the head goes back to the camera, which has the crosshair again already. */
    private static boolean returning;
    /** Every {@link #silent} arrives in one tick, for a sequence that races something in flight. */
    public static boolean now;
    /** {@link #silent} has turned in this tick: a second call only asks whether it looks there. */
    private static boolean turned;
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
        LocalClientPlayerEntity p = Minecraft.getInstance().player;
        turned = false;
        if (p == null) drop(null);
        else if (returning && turn(p, p.yaw, p.pitch, Float.MAX_VALUE)) drop(p);
        else if (!returning && ticksLeft > 0 && --ticksLeft == 0) goBack();
    }

    private static void goBack() {
        forward = false;
        returning = true;
        ticksLeft = HOLD_TICKS;
        speed = 0;
    }

    /** The head may have gone round the other way: the camera takes the whole circles over, which nobody sees, or the server would see a jump of 360 degrees. */
    private static void drop(LocalClientPlayerEntity p) {
        float circles = p == null ? 0 : complyGcd(Math.round((yaw - p.yaw) / 360f) * 360f, 0);
        if (circles != 0) {
            p.yaw += circles;
            p.lastYaw += circles;
            p.headYaw += circles;
            p.lastHeadYaw += circles;
            p.easedYaw += circles;
            p.lastEasedYaw += circles;
        }
        ticksLeft = 0;
        speed = 0;
        returning = forward = false;
    }

    public static boolean silentActive() { return ticksLeft > 0; }

    /** The crosshair is the camera's again at once; the head follows in the next ticks. */
    public static void clear() { if (silentActive() && !returning) goBack(); }

    /** Mixin hook: a click or a throw goes where the camera looks, so the head is there at once. */
    public static void clicks() { if (returning) drop(Minecraft.getInstance().player); }

    /** Until the rotation ends, the forward key is held instead of the keys that keep the player's own direction. */
    public static void keepForward() { forward = true; }

    /** Turns towards {@code point} like a hand does. Call it every tick while needed; true once it looks there. */
    public static boolean silent(LocalClientPlayerEntity p, Vec3d point) { return silent(p, point, Float.MAX_VALUE); }

    /** At most {@code maxStep} degrees per tick. */
    public static boolean silent(LocalClientPlayerEntity p, Vec3d point, float maxStep) {
        if (!silentActive()) {
            yaw = p.yaw;
            pitch = p.pitch;
        }
        if (returning) speed = 0;
        returning = false;
        ticksLeft = HOLD_TICKS;
        Vec3d d = point.subtract(p.getEyePosition(1));
        float toYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f, toPitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        boolean there = turned ? Math.hypot(MathHelper.wrapDegrees(toYaw - yaw), toPitch - pitch) <= mouseGcd() : turn(p, toYaw, toPitch, maxStep);
        turned = true;
        turning = !there;
        return there;
    }

    /** Looks at {@code point} in this tick, for what cannot wait. */
    public static void snap(LocalClientPlayerEntity p, Vec3d point) {
        turned = false;
        now = true;
        silent(p, point);
        now = false;
    }

    /** One tick of a turn; true when it arrives. */
    private static boolean turn(LocalClientPlayerEntity p, float toYaw, float toPitch, float maxStep) {
        float side = MathHelper.wrapDegrees(toYaw - yaw), up = toPitch - pitch, left = (float) Math.hypot(side, up);
        speed = now ? left : Math.min(step(left, speed), maxStep);
        boolean there = speed >= left;
        float part = there ? 1 : speed / left * (0.92f + 0.08f * ThreadLocalRandom.current().nextFloat());
        yaw = complyGcd(yaw + side * part, p.yaw);
        pitch = Math.clamp(complyGcd(pitch + up * part, p.pitch), -90f, 90f);
        return there;
    }

    /** Degrees to turn in this tick with {@code left} to go, after {@code before} in the last one: 90 degrees take four ticks. */
    public static float step(float left, float before) {
        float most = Math.max(before + FASTER, left * START);
        return Math.min(left, Math.max(SMALL, Math.min(left * SLOWER, before == 0 ? left * START : most)));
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

    /** Mixin hook: as {@link #apply}, for the crosshair. */
    public static void applyPick() { if (!returning) apply(); }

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

    /** The smallest rotation step the real mouse can make. */
    public static float mouseGcd() {
        double s = Minecraft.getInstance().options.mouseSensitivity * 0.6 + 0.2;
        return (float) (s * s * s * 8.0 * 0.15);
    }

    /** Rounds an angle to the nearest mouse GCD step, relative to a base angle. */
    private static float complyGcd(float angle, float base) {
        float gcd = mouseGcd();
        if (gcd < 1e-6f) return angle;
        return base + Math.round((angle - base) / gcd) * gcd;
    }

    private Rotations() {}
}
