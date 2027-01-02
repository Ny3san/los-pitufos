package dev.pitufos.client.rotation;

/**
 * What Aim Assist adds to the hand on the mouse: it speeds up and slows down like one, and lets go as soon as the hand
 * pulls away from the target. It never turns against it. Same file in mc-1.8.9.
 */
public final class AimPull {
    /** Seconds in which the help follows a change, and in which an old mouse movement is forgotten. */
    private static final double FOLLOW = 0.08;
    /** Part of the way left per second near the target. */
    private static final double ARRIVE = 10;
    /** Degrees of the hand against the help that let it go, and for how long. */
    private static final double AWAY = 0.5;
    private static final long REST = 300_000_000L;
    /** Longest frame that counts, so a pause in the mouse movement is not made up for in one jump. */
    private static final double LONGEST_FRAME = 0.05;

    private long last = System.nanoTime(), freeUntil = last;
    private double hand, rate, owedYaw, owedPitch;
    /** Degrees to turn now, in whole steps of the mouse. */
    public double yaw, pitch;

    /** The player has just pulled the camera off the target. */
    public boolean released(long now) { return now - freeUntil < 0; }

    /**
     * One frame with the target {@code yaw} and {@code pitch} degrees away and the mouse moving by {@code handYaw} and
     * {@code handPitch}. {@code speed} is in degrees per second; {@code ease} above 0 glides by that part of the way
     * left per second instead. With {@code follow} the help never turns more than the hand does.
     */
    public void frame(long now, double yaw, double pitch, double handYaw, double handPitch, double speed, double ease, boolean follow, double gcd) {
        this.yaw = this.pitch = 0;
        double gap = (now - last) / 1e9, seconds = Math.min(gap, LONGEST_FRAME), left = Math.hypot(yaw, pitch);
        last = now;
        boolean there = left < 0.01;
        double along = there ? 0 : (handYaw * yaw + handPitch * pitch) / left;
        hand = hand * Math.exp(-gap / FOLLOW) + along;
        if (hand < -AWAY) freeUntil = now + REST;
        else if (hand > AWAY) freeUntil = now;
        if (there || along < 0 || hand < 0 || released(now)) {
            rate = owedYaw = owedPitch = 0;
            return;
        }
        if (gap > 3 * LONGEST_FRAME) rate = 0;
        rate += ((ease > 0 ? left * ease : Math.min(speed, left * ARRIVE)) - rate) * (1 - Math.exp(-seconds / FOLLOW));
        double turn = Math.min(rate * seconds, left);
        if (follow) turn = Math.min(turn, Math.hypot(handYaw, handPitch));
        owedYaw += yaw * turn / left;
        owedPitch += pitch * turn / left;
        // whole mouse steps, or the rotation leaves the grid that Grim checks
        this.yaw = gcd > 1e-6 ? Math.rint(owedYaw / gcd) * gcd : owedYaw;
        this.pitch = gcd > 1e-6 ? Math.rint(owedPitch / gcd) * gcd : owedPitch;
        owedYaw -= this.yaw;
        owedPitch -= this.pitch;
    }
}
