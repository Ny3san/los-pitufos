package dev.pitufos.client.nativelib;

/** Replaces the mod's class: the Rust code is linked into the DLL, which registers these methods before the mod starts. */
public final class Native {
    public static boolean available() { return true; }

    public static native long buildTargets(long targets, int count, long palette, long params, long linesOut, long quadsOut);
    public static native void stepParticles(long data, int count, float dt, float time);
    public static native int buildMenu(long commands, int count, long out);
    public static native void stepPetals(long data, int count, float dt, float time);

    private Native() {}

    public static native int roleTier(long first, long second);
    public static native void bakeMenuTexture(long pixels, int width, int height, boolean glass);
}
