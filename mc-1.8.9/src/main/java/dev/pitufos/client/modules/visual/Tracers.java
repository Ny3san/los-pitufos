package dev.pitufos.client.modules.visual;

import dev.pitufos.client.gui.Canvas;
import dev.pitufos.client.gui.Icons;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.minecraft.entity.living.player.PlayerEntity;

/** Points at other players: a line from the crosshair, or an arrow for those outside the screen. */
public final class Tracers extends Module {
    /** Red next to you, green from this far on. */
    private static final double FAR = 60;
    private final ModeSetting style = add(new ModeSetting("Style", "Lines", "Lines", "Arrows")
        .desc("Lines: from the crosshair to every player. Arrows: around the crosshair, only for players outside the screen."));
    private final NumberSetting range = add(new NumberSetting("Range", 256, 16, 512, 8).suffix("m"));
    private final ColorSetting color = add(new ColorSetting("Color", "#FFFFFFC8"));
    private final BoolSetting byDistance = add(new BoolSetting("Distance Colors", false).desc("Red when close, green from 60 m on. Friends and teammates keep their color."));
    private final ModeSetting target = add(new ModeSetting("Target", "Body", "Head", "Body", "Feet"));
    private final BoolSetting stem = add(new BoolSetting("Stem", true).desc("A line from the feet to the head of the player."));
    private final NumberSetting width = add(new NumberSetting("Line Width", 1.5, 0.5, 5, 0.5));
    private final NumberSetting radius = add(new NumberSetting("Arrow Radius", 40, 10, 95, 5).suffix("%").desc("Distance from the crosshair. 100% is the edge of the screen."));
    private final NumberSetting size = add(new NumberSetting("Arrow Size", 12, 6, 24, 1).whole());
    private final BoolSetting blink = add(new BoolSetting("Blink", true));
    private final BoolSetting meters = add(new BoolSetting("Show Distance", true));
    private final PlayerFilter filter = new PlayerFilter();
    private final float[] point = new float[2];

    public Tracers() {
        super("Tracers", "Points at other players with lines or arrows.", Category.VISUAL, "ESP");
        filter.rows.forEach(this::add);
        target.visibleWhen(() -> style.is("Lines"));
        stem.visibleWhen(() -> style.is("Lines"));
        width.visibleWhen(() -> style.is("Lines"));
        radius.visibleWhen(() -> style.is("Arrows"));
        size.visibleWhen(() -> style.is("Arrows"));
        blink.visibleWhen(() -> style.is("Arrows"));
        meters.visibleWhen(() -> style.is("Arrows"));
    }

    private int colorOf(PlayerEntity p, double distance) {
        return filter.color(p, byDistance.on() ? Colors.lerp(0xFFFF453A, 0xFF30D158, (float) (distance / FAR)) | 0xFF000000 : color.argb());
    }

    @Override public void onRender3d() {
        if (!style.is("Lines")) return;
        var view = EspDraw.view();
        double height = target.is("Head") ? 0.95 : target.is("Body") ? 0.5 : 0;
        Render3D.begin(true, width.flt());
        for (int i = 0; i < mc.world.players.size(); i++) {
            PlayerEntity p = mc.world.players.get(i);
            if (!filter.shows(p)) continue;
            double x = EspDraw.x(p), y = EspDraw.y(p), z = EspDraw.z(p), distance = Math.sqrt(view.dist2(x, y, z));
            if (distance > range.dbl()) continue;
            int argb = colorOf(p, distance);
            EspDraw.tracer(x, y + p.height * height, z, true, argb);
            if (stem.on() && view.onScreen(x, y + 1, z, 1.5)) Render3D.line(x, y, z, x, y + p.height, z, argb);
        }
        Render3D.end();
    }

    @Override public void onRenderHud(Canvas c) {
        if (!style.is("Arrows")) return;
        UiAtlas.prepare();
        var view = EspDraw.view();
        double flat = Math.max(1e-4, Math.hypot(view.fx, view.fz)), fx = view.fx / flat, fz = view.fz / flat;
        float away = c.height / 2f * radius.flt() / 100;
        for (int i = 0; i < mc.world.players.size(); i++) {
            PlayerEntity p = mc.world.players.get(i);
            double x = EspDraw.x(p), y = EspDraw.y(p), z = EspDraw.z(p), dx = x - view.x, dz = z - view.z, distance = Math.sqrt(view.dist2(x, y, z));
            if (distance > range.dbl() || !filter.shows(p)) continue;
            if (EspDraw.project(x, y + p.height / 2, z, c, point) && point[0] >= 0 && point[0] <= c.width && point[1] >= 0 && point[1] <= c.height) continue;
            // straight ahead is up, behind you is down
            arrow(c, away, (float) Math.atan2(dz * fx - dx * fz, dx * fx + dz * fz), colorOf(p, distance), distance);
        }
    }

    private void arrow(Canvas c, float away, float angle, int color, double distance) {
        int argb = blink.on() ? Colors.mulAlpha(color, 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() % 1000 / 1000.0 * 2 * Math.PI)) : color, side = size.intValue();
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(c.width / 2f, c.height / 2f);
        pose.rotate(angle);
        pose.translate(0, -away);
        UiAtlas.sprite(c, Icons.ARROW.ordinal(), -side / 2, -side / 2, side, argb);
        pose.popMatrix();
        if (!meters.on()) return;
        String text = Math.round(distance) + "m";
        float below = away - side / 2f - 6;
        pose.pushMatrix();
        pose.translate(c.width / 2f + (float) Math.sin(angle) * below, c.height / 2f - (float) Math.cos(angle) * below);
        UiAtlas.text(c, text, -UiAtlas.width(text, 0.8f) / 2, -4, argb, 0.8f);
        pose.popMatrix();
    }
}
