package dev.pitufos.client.rotation;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Silent rotation: the crosshair pick, the movement packets, the walking physics and your own model (F5) use it, the camera does not.
 * {@code MinecraftMixin}, {@code LocalPlayerMixin}, {@code PlayerMixin}, {@code LivingEntityMixin} and {@code KeyboardInputMixin}
 * swap it in. The physics must agree with the packets, or GrimAC flags Simulation.
 * shortcut: no effect on yaw while riding (vanilla uses the head yaw there), handle it if a module needs it.
 */
public final class Rotations {
    private static final float MAX_STEP = 90f;
    /** Ticks the rotation outlives its last request, so short waits between clicks do not flick back. */
    private static final int HOLD_TICKS = 3;
    /** Makes {@code Math.round} snap to the nearest of the 8 key directions: 0.5 / sin(22.5°). */
    private static final double DIAGONAL = 1.30656;

    private static float yaw, pitch;
    private static int ticksLeft;
    private static float realYaw, realPitch;
    private static boolean applied;
    /** The silent rotation of the last tick, for the model; only valid if {@link #wasActive}. */
    private static float lastYaw, lastPitch;
    private static boolean wasActive;
    /** Farthest the head turns before the body follows, as on other players. */
    private static final float NECK = 50f;
    /** The player walks where the silent rotation looks, so a sprint survives any turn. */
    private static boolean forward;

    /** Called once per client tick, before any module can request a rotation. */
    public static void tick() {
        wasActive = silentActive();
        lastYaw = yaw;
        lastPitch = pitch;
        if (ticksLeft > 0 && --ticksLeft == 0) forward = false;
    }

    /** Mixin hook: your own model looks where the server and the other players see you look. */
    public static void show(LocalPlayer p, LivingEntityRenderState state, float partial) {
        if (!wasActive && !silentActive()) return;
        float head = Mth.rotLerp(partial, wasActive ? lastYaw : p.getYRot(), silentActive() ? yaw : p.getYRot());
        float look = Mth.lerp(partial, wasActive ? lastPitch : p.getXRot(), silentActive() ? pitch : p.getXRot());
        float neck = Mth.wrapDegrees(head - state.bodyRot);
        state.bodyRot += neck - Math.clamp(neck, -NECK, NECK);
        neck = Math.clamp(neck, -NECK, NECK);
        state.yRot = state.isUpsideDown ? -neck : neck;
        state.xRot = state.isUpsideDown ? -look : look;
    }

    public static boolean silentActive() { return ticksLeft > 0; }

    public static void clear() {
        ticksLeft = 0;
        forward = false;
    }

    /** Until the rotation ends, the forward key is held instead of the keys that keep the player's own direction. */
    public static void keepForward() { forward = true; }

    /** Turns towards {@code point}, at most {@link #MAX_STEP} degrees per call. Call every tick while needed. */
    public static void silent(LocalPlayer p, Vec3 point) { silent(p, point, MAX_STEP); }

    public static void silent(LocalPlayer p, Vec3 point, float maxStep) {
        if (!silentActive()) {
            yaw = p.getYRot();
            pitch = p.getXRot();
        }
        Vec3 d = point.subtract(p.getEyePosition());
        float targetYaw = (float) Math.toDegrees(Math.atan2(d.z, d.x)) - 90f;
        float targetPitch = (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        yaw = complyGcd(Mth.approachDegrees(yaw, targetYaw, maxStep), p.getYRot());
        pitch = complyGcd(Mth.approach(pitch, targetPitch, maxStep), p.getXRot());
        ticksLeft = HOLD_TICKS;
    }

    /**
     * The smallest rotation step the real mouse can produce: {@code 0.15 * (sensitivity * 0.6 + 0.2)^3 * 8}.
     * Any rotation not on this grid flags GrimAC's GCD check.
     */
    public static float mouseGcd() {
        double s = Minecraft.getInstance().options.sensitivity().get() * 0.6 + 0.2;
        return (float) (s * s * s * 8.0 * 0.15);
    }

    /** Rounds an angle to the nearest mouse GCD step, relative to a base angle. */
    private static float complyGcd(float angle, float base) {
        float gcd = mouseGcd();
        if (gcd < 1e-6f) return angle;
        return base + Math.round((angle - base) / gcd) * gcd;
    }

    private static boolean walks(Object entity) {
        LocalPlayer p = Minecraft.getInstance().player;
        return entity == p && p != null && silentActive() && !p.isPassenger();
    }

    /** Mixin hook: around the player's jump and travel. Other entities (and the server thread) pass through. */
    public static void applyWalking(Object entity) { if (walks(entity)) apply(); }

    public static void restoreWalking(Object entity) { if (walks(entity)) restore(); }

    /** Mixin hook: the keys that, under the silent yaw, walk closest to where {@code in} walks under the camera yaw. */
    public static Input walkKeys(Object input, Input in) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!walks(p) || p.input != input) return in;
        if (forward) return new Input(true, false, false, false, in.jump(), in.shift(), in.sprint());
        int ahead = (in.forward() ? 1 : 0) - (in.backward() ? 1 : 0);
        int left = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
        if (ahead == 0 && left == 0) return in;
        double angle = Math.atan2(left, ahead) + Math.toRadians(yaw - p.getYRot());
        long f = Math.round(Math.cos(angle) * DIAGONAL), l = Math.round(Math.sin(angle) * DIAGONAL);
        return new Input(f > 0, f < 0, l > 0, l < 0, in.jump(), in.shift(), in.sprint());
    }

    /** Mixin hook: the player has the silent rotation until {@link #restore()}. */
    public static void apply() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!silentActive() || p == null) return;
        realYaw = p.getYRot();
        realPitch = p.getXRot();
        p.setYRot(yaw);
        p.setXRot(pitch);
        applied = true;
    }

    public static void restore() {
        if (!applied) return;
        applied = false;
        LocalPlayer p = Minecraft.getInstance().player;
        p.setYRot(realYaw);
        p.setXRot(realPitch);
    }

    private Rotations() {}
}
