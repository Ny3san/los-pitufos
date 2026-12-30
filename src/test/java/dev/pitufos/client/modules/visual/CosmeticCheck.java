package dev.pitufos.client.modules.visual;

/** Every model unpacks, and its animation neither jumps between two frames, nor where the loop starts again, nor when the player changes what he does. */
public final class CosmeticCheck {
    /** Pixels by which the way of a corner may differ from its way in the frame before, at 60 fps. */
    private static final float JERK = 0.8f;

    public static void run() throws ReflectiveOperationException {
        var loop = CosmeticModel.Motion.class.getDeclaredField("loop");
        var wings = CosmeticModel.Motion.class.getDeclaredField("wings");
        var last = CosmeticModel.Motion.class.getDeclaredField("last");
        for (var field : new java.lang.reflect.Field[] {loop, wings, last}) field.setAccessible(true);
        for (CosmeticModel m : CosmeticModel.ALL) {
            var motion = new CosmeticModel.Motion();
            m.pose(motion, 0);
            if (m.quads.length == 0 || m.quads.length % 4 != 0 || m.at.length != m.colors.length * 6) throw new AssertionError(m.name + " has no faces");
            for (int c : m.quads) if (c >= m.colors.length) throw new AssertionError(m.name + " names a corner it does not have");
            float[] before = null, standing = null;
            float moved = 0;
            float[] way = new float[m.at.length / 6];
            // two loops of each: standing, running, falling, sneaking, flying, standing
            for (int frame = 0; frame < 6 * 2 * 192; frame++) {
                int doing = frame / (2 * 192);
                if (frame == 192) standing = m.at.clone();
                last.setLong(motion, System.nanoTime() - 1_000_000_000L / 60);
                motion.step(doing == 1 ? 1 : 0, doing == 2 ? 1 : 0, doing == 3, doing == 4, 1);
                m.pose(motion, 0);
                if (before != null) for (int i = 0; i < before.length; i += 6) {
                    float x = m.at[i] - before[i], y = m.at[i + 1] - before[i + 1], z = m.at[i + 2] - before[i + 2], far = (float) Math.sqrt(x * x + y * y + z * z);
                    if (!(Math.abs(far - way[i / 6]) < JERK)) throw new AssertionError(m.name + " jumps from " + way[i / 6] + " to " + far + " pixels in frame " + frame);
                    way[i / 6] = far;
                }
                before = m.at.clone();
                if (doing == 3) for (int i = 0; i < before.length; i++) moved = Math.max(moved, i % 6 < 3 ? Math.abs(before[i] - standing[i]) : 0);
            }
            if (m.rigged() && moved < 0.3f) throw new AssertionError(m.name + " does not notice that you sneak");
            m.shade(new float[] {1 / 16f, 0, 0, 0, 0, -1 / 16f, 0, 0, 0, 0, -1 / 16f, 0, 0, 1, -4, 1});
            for (float value : m.seen) if (!Float.isFinite(value)) throw new AssertionError(m.name + " leaves the world");
        }
    }

    private CosmeticCheck() {}
}
