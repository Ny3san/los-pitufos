package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;

/** Draws another crosshair where vanilla would draw its own. The attack indicator below it stays. */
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
    private final BoolSetting dynamic = add(new BoolSetting("Dynamic Gap", false).desc("Opens while you move and while your attack charges."));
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

    /** Mixin hook: true when it drew the crosshair. */
    public static boolean draw(GuiGraphicsExtractor c) {
        if (!instance.isEnabled() || mc.player == null) return false;
        boolean target = instance.tint.on() && mc.crosshairPickEntity instanceof LivingEntity;
        instance.spread();
        instance.paint(c, c.guiWidth() / 2f, c.guiHeight() / 2f, (target ? instance.targetColor : instance.color).argb());
        return true;
    }

    private void spread() {
        float wanted = !dynamic.on() ? 0 : spread.flt() * (float) Math.max(Math.min(1, mc.player.getDeltaMovement().horizontalDistance() / 0.28),
            1 - mc.player.getAttackStrengthScale(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        open += (wanted - open) * 0.3f;
    }

    private void paint(GuiGraphicsExtractor c, float x, float y, int argb) {
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(0.5f, 0.5f); // half pixels, so every thickness has a middle
        if (outline.on()) shape(c, 1, Colors.mulAlpha(0xFF000000, (argb >>> 24) / 255f * 0.55f));
        shape(c, 0, argb);
        pose.popMatrix();
    }

    private void shape(GuiGraphicsExtractor c, int edge, int argb) {
        int half = thickness.intValue(), length = size.intValue() * 2, from = gap.intValue() * 2 + Math.round(open * 2);
        if (dot.on() || style.is("Dot")) c.fill(-half - edge, -half - edge, half + edge, half + edge, argb);
        if (style.is("Dot")) return;
        var pose = c.pose();
        pose.pushMatrix();
        if (style.is("Circle")) {
            int radius = length + Math.round(open * 2), wide = (int) Math.ceil(Math.PI * (radius + half) / CIRCLE);
            for (int i = 0; i < CIRCLE; i++) {
                c.fill(-wide, -radius - half - edge, wide, -radius + half + edge, argb);
                pose.rotate((float) (Math.PI * 2 / CIRCLE));
            }
        } else {
            if (style.is("X")) pose.rotate((float) Math.PI / 4);
            for (int arm = 0; arm < 4; arm++) { // right, down, left, up
                if (arm < 3 || !style.is("T")) c.fill(from - edge, -half - edge, from + length + edge, half + edge, argb);
                pose.rotate((float) Math.PI / 2);
            }
        }
        pose.popMatrix();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {
            boolean two = tint.on();
            paint(c, x + w / (two ? 3f : 2f), y + Preview.MIDDLE, color.argb());
            if (two) paint(c, x + w * 2 / 3f, y + Preview.MIDDLE, targetColor.argb());
        });
    }
}
