package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.entity.living.LivingEntity;

/** Draws another crosshair where vanilla would draw its own. */
public final class CustomCrosshair extends Module {
    private static final int CIRCLE = 32;
    private static CustomCrosshair instance;
    private final ModeSetting style = add(new ModeSetting("Style", "Cross", "Cross", "T", "X", "Dot", "Circle"));
    private final NumberSetting size = add(new NumberSetting("Size", 6, 1, 20, 1).whole());
    private final NumberSetting gap = add(new NumberSetting("Gap", 2, 0, 16, 1).whole());
    private final NumberSetting thickness = add(new NumberSetting("Thickness", 2, 1, 5, 1).whole());
    private final BoolSetting dot = add(new BoolSetting("Center Dot", false));
    private final BoolSetting outline = add(new BoolSetting("Outline", true));
    private final ColorSetting color = add(new ColorSetting("Color", "#FFFFFF"));
    private final BoolSetting tint = add(new BoolSetting("Target Tint", false).desc("Another color while you look at someone in reach."));
    private final ColorSetting targetColor = add(new ColorSetting("Target Color", "#FF453A"));
    private final BoolSetting dynamic = add(new BoolSetting("Dynamic Gap", false).desc("Opens while you move."));
    private final NumberSetting spread = add(new NumberSetting("Gap Spread", 4, 1, 12, 1));
    private float open;

    public CustomCrosshair() {
        super("Custom Crosshair", "Your own crosshair: shape, size and color.", Category.VISUAL, "Screen");
        gap.visibleWhen(() -> !style.is("Dot") && !style.is("Circle"));
        dot.visibleWhen(() -> !style.is("Dot"));
        targetColor.visibleWhen(tint::on);
        dynamic.visibleWhen(() -> !style.is("Dot"));
        spread.visibleWhen(() -> dynamic.on() && !style.is("Dot"));
        instance = this;
    }

    /** Mixin hook, where the game draws its own: true when this one took its place. */
    public static boolean draw() {
        if (!instance.isEnabled()) return false;
        Canvas.hud(instance::paint);
        return true;
    }

    private void paint(Canvas c) {
        UiAtlas.prepare();
        float wanted = dynamic.on() ? spread.flt() * (float) Math.min(1, Math.sqrt(mc.player.velocityX * mc.player.velocityX + mc.player.velocityZ * mc.player.velocityZ) / 0.28) : 0;
        open += (wanted - open) * 0.3f;
        int argb = (tint.on() && mc.targetEntity instanceof LivingEntity ? targetColor : color).argb();
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(c.width / 2f, c.height / 2f);
        pose.scale(0.5f, 0.5f); // half pixels, so every thickness has a middle
        if (outline.on()) shape(c, 1, Colors.mulAlpha(0xFF000000, (argb >>> 24) / 255f * 0.55f));
        shape(c, 0, argb);
        pose.popMatrix();
    }

    private void shape(Canvas c, int edge, int argb) {
        int half = thickness.intValue(), length = size.intValue() * 2, from = gap.intValue() * 2 + Math.round(open * 2);
        if (dot.on() || style.is("Dot")) UiAtlas.fill(c, -half - edge, -half - edge, half + edge, half + edge, argb);
        if (style.is("Dot")) return;
        var pose = c.pose();
        pose.pushMatrix();
        if (style.is("Circle")) {
            int radius = length + Math.round(open * 2), wide = (int) Math.ceil(Math.PI * (radius + half) / CIRCLE);
            for (int i = 0; i < CIRCLE; i++) {
                UiAtlas.fill(c, -wide, -radius - half - edge, wide, -radius + half + edge, argb);
                pose.rotate((float) (Math.PI * 2 / CIRCLE));
            }
        } else {
            if (style.is("X")) pose.rotate((float) Math.PI / 4);
            for (int arm = 0; arm < 4; arm++) { // right, down, left, up
                if (arm < 3 || !style.is("T")) UiAtlas.fill(c, from - edge, -half - edge, from + length + edge, half + edge, argb);
                pose.rotate((float) Math.PI / 2);
            }
        }
        pose.popMatrix();
    }
}
