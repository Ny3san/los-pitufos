package dev.pitufos.client.modules.visual;

import dev.pitufos.client.PitufosClient;
import dev.pitufos.client.gui.Icons;
import dev.pitufos.client.gui.Preview;
import dev.pitufos.client.gui.UiAtlas;
import dev.pitufos.client.memory.Layers;
import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.render.TargetRenderer;
import dev.pitufos.client.render.TargetSet;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3f;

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

    private final TargetSet targets = new TargetSet();
    private final TargetRenderer.Style draw = new TargetRenderer.Style();
    private final int[] palette = {0, 0, 0, TargetRenderer.ENABLED | TargetRenderer.DYE_TRACER};
    private final Vector3f point = new Vector3f();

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
        draw.tracer = draw.walls = true;
        Layers.onRelease(Layers.Layer.WORLD, targets::release);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR,
            Identifier.fromNamespaceAndPath(PitufosClient.MOD_ID, "tracers"), (gui, delta) -> arrows(gui));
    }

    @Override public void onDisable() {
        targets.release();
        UiAtlas.releaseWorld(this);
    }

    private int colorOf(Player p, double distance) {
        return filter.color(p, byDistance.on() ? distanceColor(distance) : color.argb());
    }

    private static int distanceColor(double distance) { return Colors.lerp(0xFFFF453A, 0xFF30D158, (float) Math.min(1, distance / FAR)) | 0xFF000000; }

    @Override public void onRender3d(LevelRenderContext ctx) {
        if (!style.is("Lines") || mc.level == null || mc.player == null) return;
        var view = EspDraw.view();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double height = target.is("Head") ? 0.95 : target.is("Body") ? 0.5 : 0;
        var players = mc.level.players();
        targets.clear();
        Render3D.Batch stems = stem.on() ? Render3D.begin(ctx, view.cam, true) : null;
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            if (!filter.shows(p)) continue;
            double x = p.xOld + (p.getX() - p.xOld) * partial, y = p.yOld + (p.getY() - p.yOld) * partial, z = p.zOld + (p.getZ() - p.zOld) * partial;
            double distance = Math.sqrt(view.dist2(x, y, z)), at = y + p.getBbHeight() * height;
            if (distance > range.dbl()) continue;
            int argb = colorOf(p, distance);
            targets.add(x, at, z, x, at, z, 0, argb);
            if (stems != null && view.onScreen(x, y + 1, z, 1.5)) stems.line(x, y, z, x, y + p.getBbHeight(), z, argb, width.flt());
        }
        if (stems != null) stems.draw();
        palette[2] = color.argb() | (byDistance.on() ? 0xFF000000 : 0);
        draw.lineWidth = width.flt() / 0.75f; // the renderer draws tracers thinner than outlines
        draw.range = range.dbl();
        TargetRenderer.draw(ctx, targets, palette, draw);
    }

    private void arrows(GuiGraphicsExtractor c) {
        if (!isEnabled() || !style.is("Arrows") || mc.level == null || mc.player == null) return;
        UiAtlas.prepareWorld(this);
        var view = EspDraw.view();
        double flat = Math.max(1e-4, Math.hypot(view.fx(), view.fz()));
        double fx = view.fx() / flat, fz = view.fz() / flat;
        float middleX = c.guiWidth() / 2f, middleY = c.guiHeight() / 2f, away = middleY * radius.flt() / 100;
        var players = mc.level.players();
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            double dx = p.getX() - view.cam.x, dz = p.getZ() - view.cam.z, distance = Math.sqrt(view.dist2(p.getX(), p.getY(), p.getZ()));
            if (distance > range.dbl() || !filter.shows(p)) continue;
            if (EspDraw.project(p.getX(), p.getY() + p.getBbHeight() / 2, p.getZ(), point)
                && point.x >= 0 && point.x <= c.guiWidth() && point.y >= 0 && point.y <= c.guiHeight()) continue;
            // straight ahead is up, behind you is down
            float angle = (float) Math.atan2(dz * fx - dx * fz, dx * fx + dz * fz);
            arrow(c, middleX, middleY, away, angle, colorOf(p, distance), distance);
        }
    }

    private void arrow(GuiGraphicsExtractor c, float middleX, float middleY, float away, float angle, int color, double distance) {
        int argb = blink.on() ? Colors.mulAlpha(color, 0.65f + 0.35f * (float) Math.sin(System.currentTimeMillis() % 1000 / 1000.0 * 2 * Math.PI)) : color, side = size.intValue();
        var pose = c.pose();
        pose.pushMatrix();
        pose.translate(middleX, middleY);
        pose.rotate(angle);
        pose.translate(0, -away);
        UiAtlas.sprite(c, Icons.ARROW.ordinal(), -side / 2, -side / 2, side, argb);
        pose.popMatrix();
        if (!meters.on()) return;
        String text = Math.round(distance) + "m";
        float below = away - side / 2f - 6;
        pose.pushMatrix();
        pose.translate(middleX + (float) Math.sin(angle) * below, middleY - (float) Math.cos(angle) * below);
        UiAtlas.text(c, text, -UiAtlas.width(text, 0.8f) / 2, -4, argb, 0.8f);
        pose.popMatrix();
    }

    @Override public int previewHeight(HeaderSetting page) { return Preview.HEIGHT; }

    @Override public void drawPreview(GuiGraphicsExtractor c, int x, int y, int w, int mouseX, int mouseY) {
        Preview.scene(c, x, y, w, () -> {
            boolean arrows = style.is("Arrows");
            int middle = x + w / 2, center = arrows ? y + Preview.MIDDLE : y + 12;
            for (int i = 0; i < 3; i++) {
                int meters = 12 + 24 * i, argb = filter.sample(i, byDistance.on() ? distanceColor(meters) : color.argb());
                if (argb == 0) continue;
                if (arrows) {
                    arrow(c, middle, center, 12 + 0.3f * radius.flt(), (float) Math.PI * (i * 2 - 1) / 3, argb, meters);
                    continue;
                }
                int at = x + w * (i * 2 + 1) / 6, feet = y + Preview.FLOOR + 6;
                Preview.doll(c, at, feet, 1);
                Preview.line(c, middle, center, at, feet - (target.is("Head") ? 30 : target.is("Body") ? 16 : 0), argb, width.flt());
                if (stem.on()) Preview.line(c, at, feet, at, feet - 32, argb, width.flt());
            }
            Preview.crosshair(c, middle, center);
        });
    }
}
