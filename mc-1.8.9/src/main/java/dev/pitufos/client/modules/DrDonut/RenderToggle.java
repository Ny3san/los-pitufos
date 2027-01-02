package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.setting.NumberSetting;

/** A short drop of the render distance makes a newer server send the chunks again, now with what is down there. A 1.8 server does not read the distance. */
public final class RenderToggle extends Module {
    private static final int LOW_TICKS = 10, ABOVE = 2;
    private final NumberSetting height = add(new NumberSetting("Y Level", -1, -60, 60, 1).desc("Reloads once each time you get below this height."));
    private final NumberSetting low = add(new NumberSetting("Low Distance", 2, 2, 8, 1).whole().suffix(" chunks"));
    private int normal, left;
    private boolean armed;

    public RenderToggle() {
        super("Render Toggle", "Lowers your render distance for a moment when you dig below a height, so the chunks load again. Only works on servers newer than 1.8.",
            Category.DRDONUT, "Bases");
    }

    @Override public void onEnable() { armed = true; left = 0; }
    @Override public void onDisable() { restore(); }

    private void restore() {
        if (left > 0) distance(normal);
        left = 0;
    }

    private static void distance(int chunks) {
        mc.options.viewDistance = chunks;
        mc.options.syncClientSettings();
    }

    @Override public void onTick() {
        if (mc.player == null) { restore(); return; }
        if (left > 0 && --left == 0) distance(normal);
        double y = mc.player.y;
        if (y >= height.dbl() + ABOVE) armed = true;
        else if (y < height.dbl() && armed && left == 0) {
            armed = false;
            normal = mc.options.viewDistance;
            left = LOW_TICKS;
            distance(Math.min(normal, low.intValue()));
        }
    }
}
