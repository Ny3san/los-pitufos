package dev.pitufos.client.modules.DrDonut;

import dev.pitufos.client.module.Category;
import dev.pitufos.client.module.Module;
import dev.pitufos.client.render.Colors;
import dev.pitufos.client.render.EspDraw;
import dev.pitufos.client.render.Render3D;
import dev.pitufos.client.setting.BoolSetting;
import dev.pitufos.client.setting.ColorSetting;
import dev.pitufos.client.setting.HeaderSetting;
import dev.pitufos.client.setting.ModeSetting;
import dev.pitufos.client.setting.NumberSetting;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.MobSpawnerBlockEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;

/** Highlights mob spawners in loaded chunks. */
public final class SpawnerFinder extends Module {
    private final HeaderSetting hTargets = add(new HeaderSetting("Targets"));
    private final BoolSetting notify = add(new BoolSetting("Chat Notify", true).desc("Print coordinates in chat when a new spawner is found."));
    private final BoolSetting sound = add(new BoolSetting("Sound", false).desc("Also plays a sound for it."));
    private final HeaderSetting hDisplay = add(new HeaderSetting("Display"));
    private final ModeSetting style = add(new ModeSetting("Style", "Both", EspDraw.STYLES).desc("Outline, filled box or both."));
    private final NumberSetting lineWidth = add(new NumberSetting("Line Width", 2.5, 0.5, 8.0, 0.5));
    private final NumberSetting fillAlpha = add(new NumberSetting("Fill Opacity", 0.3, 0.02, 1.0, 0.01));
    private final NumberSetting range = add(new NumberSetting("Range", 128, 16, 512, 8).suffix("m"));
    private final BoolSetting walls = add(new BoolSetting("Through Walls", true));
    private final BoolSetting fade = add(new BoolSetting("Distance Fade", false));
    private final HeaderSetting hLines = add(new HeaderSetting("Lines"));
    private final BoolSetting tracers = add(new BoolSetting("Tracers", false));
    private final BoolSetting tracerSame = add(new BoolSetting("Tracer Uses Outline Color", true));
    private final ColorSetting tracerColor = add(new ColorSetting("Tracer Color", "#FFFFFFC8"));
    private final BoolSetting beam = add(new BoolSetting("Sky Beam", false).desc("Vertical line above each spawner so it is easy to spot from afar."));
    private final NumberSetting beamHeight = add(new NumberSetting("Beam Height", 64, 8, 320, 8).suffix("m"));
    private final ColorSetting beamColor = add(new ColorSetting("Beam Color", "#28FF78B4"));
    private final HeaderSetting hColors = add(new HeaderSetting("Colors"));
    private final ColorSetting outlineColor = add(new ColorSetting("Outline Color", "#28FF78"));
    private final BoolSetting sameFill = add(new BoolSetting("Fill Matches Outline", true));
    private final ColorSetting fillColor = add(new ColorSetting("Fill Color", "#28FF78"));

    private final List<BlockPos> targets = new ArrayList<>();
    private final Set<BlockPos> announced = new HashSet<>();
    private ClientWorld world;
    private int ticks;

    public SpawnerFinder() {
        super("SpawnerFinder", "Highlights mob spawners so you can find dungeons and farms.", Category.DRDONUT, "Spawners");
        fillAlpha.visibleWhen(() -> !style.is("Outline"));
        sameFill.visibleWhen(() -> !style.is("Outline"));
        fillColor.visibleWhen(() -> !style.is("Outline") && !sameFill.on());
        beamHeight.visibleWhen(beam::on);
        beamColor.visibleWhen(beam::on);
        tracerSame.visibleWhen(tracers::on);
        tracerColor.visibleWhen(() -> tracers.on() && !tracerSame.on());
    }

    @Override public void onEnable() { ticks = 0; }
    @Override public void onDisable() { targets.clear(); announced.clear(); world = null; }

    @Override public void onTick() {
        if (mc.world == null || mc.player == null) { targets.clear(); return; }
        if (mc.world != world) {
            announced.clear();
            targets.clear();
            world = mc.world;
        }
        if (ticks++ % 10 != 0) return;
        targets.clear();
        for (BlockEntity be : mc.world.blockEntities) {
            if (!(be instanceof MobSpawnerBlockEntity spawner)) continue;
            BlockPos pos = be.getPos();
            targets.add(pos);
            if (!notify.on() && !sound.on() || Math.sqrt(mc.player.getSquaredDistanceToCenter(pos)) > range.dbl() || !announced.add(pos)) continue;
            if (notify.on()) {
                var mob = spawner.getSpawner().getDisplayEntity(mc.world);
                Donut.say("Spawner" + (mob == null ? "" : " (" + mob.getName() + ")") + " found at §a" + pos.getX() + " " + pos.getY() + " " + pos.getZ());
            }
            if (sound.on()) Donut.sound("random.orb");
        }
    }

    @Override public void onRender3d() {
        if (targets.isEmpty()) return;
        boolean outline = !style.is("Fill"), fill = !style.is("Outline");
        int line = outlineColor.argb(), inside = Colors.mulAlpha(sameFill.on() ? line : fillColor.argb(), fillAlpha.flt());
        var view = EspDraw.view();
        Render3D.begin(walls.on(), lineWidth.flt());
        for (int i = 0; i < targets.size(); i++) {
            BlockPos p = targets.get(i);
            int x = p.getX(), y = p.getY(), z = p.getZ();
            float seen = seen(p);
            if (seen == 0) continue;
            if (beam.on()) Render3D.line(x + 0.5, y + 1, z + 0.5, x + 0.5, y + 1 + beamHeight.dbl(), z + 0.5, Colors.mulAlpha(beamColor.argb(), seen));
            if (!view.onScreen(x + 0.5, y + 0.5, z + 0.5, 0.9)) continue;
            if (outline) Render3D.outline(x, y, z, x + 1, y + 1, z + 1, Colors.mulAlpha(line, seen));
            if (fill) Render3D.fill(x, y, z, x + 1, y + 1, z + 1, Colors.mulAlpha(inside, seen));
        }
        Render3D.end();
        if (!tracers.on()) return;
        Render3D.begin(walls.on(), Math.max(1, lineWidth.flt() * 0.75f));
        for (int i = 0; i < targets.size(); i++) {
            BlockPos p = targets.get(i);
            float seen = seen(p);
            if (seen > 0) EspDraw.tracer(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, walls.on(), Colors.mulAlpha(tracerSame.on() ? line : tracerColor.argb(), seen));
        }
        Render3D.end();
    }

    /** 0 out of range, else how strong the colours are. */
    private float seen(BlockPos p) {
        double distance = Math.sqrt(EspDraw.view().dist2(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5));
        return distance > range.dbl() ? 0 : fade.on() ? (float) Math.max(0.1, 1 - distance / range.dbl()) : 1;
    }
}
