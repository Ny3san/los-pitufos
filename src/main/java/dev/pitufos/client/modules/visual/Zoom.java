package dev.pitufos.client.modules.visual;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.NumberSetting;

/** Narrows the field of view while its key is down. */
public final class Zoom extends Module {
    private static final double MAX = 50;
    private static Zoom instance;

    private final NumberSetting zoom;
    private final NumberSetting smooth;
    private final BoolSetting scroll;
    private final BoolSetting slower;
    private final BoolSetting cinematic;

    /** Zoom asked for by the setting and the mouse wheel, and the one on the screen, which follows it. */
    private double wanted = 1, current = 1;
    private long frame;
    private boolean smoothCamera;

    public Zoom() {
        super("Zoom", "Zooms in while you hold its key. Bind a key first.", Category.VISUAL, "World");
        addBindMode("Hold");
        zoom = add(new NumberSetting("Zoom", 4, 1.5, 20, 0.5).suffix("x"));
        smooth = add(new NumberSetting("Smoothness", 60, 0, 100, 5).suffix("%").desc("How gently it zooms in and out. 0% jumps."));
        scroll = add(new BoolSetting("Scroll", true).desc("The mouse wheel zooms further in or out."));
        slower = add(new BoolSetting("Lower Sensitivity", true).desc("Turns the camera slower the more you zoom in."));
        cinematic = add(new BoolSetting("Cinematic Camera", false).desc("Smooth camera movement while zoomed in."));
        instance = this;
    }

    @Override public void onEnable() {
        wanted = zoom.dbl();
        if (mc.options == null) return;
        smoothCamera = mc.options.smoothCamera;
        if (cinematic.on()) mc.options.smoothCamera = true;
    }

    @Override public void onDisable() {
        wanted = 1;
        if (mc.options != null && cinematic.on()) mc.options.smoothCamera = smoothCamera;
    }

    /** Mixin hook: the field of view of this frame, in degrees. */
    public static float fov(float fov) {
        Zoom z = instance;
        if (z == null || z.current == 1 && z.wanted == 1) return fov;
        z.follow();
        return z.current == 1 ? fov : (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(fov) / 2) / z.current));
    }

    private void follow() {
        long now = System.nanoTime();
        double seconds = Math.min(0.1, (now - frame) / 1e9);
        frame = now;
        double part = smooth.dbl() == 0 ? 1 : 1 - Math.exp(-seconds * (30 - 0.25 * smooth.dbl()));
        // in steps of the same ratio, so zooming in and out look alike
        current *= Math.pow(wanted / current, part);
        if (Math.abs(current / wanted - 1) < 0.002) current = wanted;
    }

    /** Mixin hook: true when the wheel zoomed instead of changing the slot. */
    public static boolean scrolled(double notches) {
        Zoom z = instance;
        if (z == null || !z.isEnabled() || !z.scroll.on() || notches == 0) return false;
        z.wanted = Math.clamp(z.wanted * (notches > 0 ? 1.2 : 1 / 1.2), 1.1, MAX);
        return true;
    }

    public static double turn(double angle) {
        Zoom z = instance;
        return z == null || !z.isEnabled() || !z.slower.on() ? angle : angle / z.current;
    }
}
