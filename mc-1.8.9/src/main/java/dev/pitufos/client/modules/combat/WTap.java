package dev.pitufos.client.modules.combat;

import dev.pitufos.client.setting.ModeSetting;

/** Lets go of forward right after a sprint hit, so the next one can be a sprint hit again. */
public final class WTap extends HitTap {
    private static final String FORWARD = "Release W", SNEAK = "Sneak";
    private final ModeSetting way = add(new ModeSetting("Reset With", FORWARD, FORWARD, SNEAK)
        .desc("Release W: stops for a moment. Sneak: a short sneak, which ends the sprint while you keep walking."));

    public WTap() { super("WTap", "Lets go of W for a moment after your sprint hits on players.", "Lets go of W", true); }
    @Override
    void tap(int ticks) {
        if (ticks == 0) KeyTaps.letGo = 0;
        else if (way.is(SNEAK)) KeyTaps.sneak = ticks;
        else KeyTaps.letGo = ticks;
    }
}
